package com.rithish.billing.service;

import com.rithish.billing.dto.PaymentResponse;
import com.rithish.billing.dto.PayOutcome;
import com.rithish.billing.dto.PayRequest;
import com.rithish.billing.entity.Customer;
import com.rithish.billing.entity.IdempotencyKey;
import com.rithish.billing.entity.Invoice;
import com.rithish.billing.entity.Invoice.Status;
import com.rithish.billing.entity.Payment;
import com.rithish.billing.entity.Payment.PaymentStatus;
import com.rithish.billing.entity.WebhookEvent;
import com.rithish.billing.exception.ApiException;
import com.rithish.billing.repository.CustomerRepository;
import com.rithish.billing.repository.IdempotencyKeyRepository;
import com.rithish.billing.repository.InvoiceRepository;
import com.rithish.billing.repository.PaymentRepository;
import com.rithish.billing.repository.WebhookEventRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;

@Service
@RequiredArgsConstructor
public class PaymentService {

  private static final String REDIS_KEY_PREFIX = "idem:";

  private final InvoiceRepository invoiceRepository;
  private final PaymentRepository paymentRepository;
  private final IdempotencyKeyRepository idempotencyKeyRepository;
  private final CustomerRepository customerRepository;
  private final StringRedisTemplate redisTemplate;
  private final PaymentGatewaySimulator paymentGatewaySimulator;
  private final WebhookEventRepository webhookEventRepository;

  @Transactional
  public PayOutcome payInvoice(UUID invoiceId, String idempotencyKey, PayRequest request) {
    String requestHash = hashRequest(invoiceId, idempotencyKey, request);

    Optional<IdempotencyKey> cached = checkRedis(idempotencyKey, requestHash);
    if (cached.isPresent()) {
      return new PayOutcome(HttpStatus.valueOf(cached.get().getResponseStatus()), toResponseFromCache(cached.get()));
    }

    Optional<IdempotencyKey> existing = idempotencyKeyRepository.findByKey(idempotencyKey);
    if (existing.isPresent()) {
      if (existing.get().getRequestHash().equals(requestHash)) {
        return new PayOutcome(HttpStatus.valueOf(existing.get().getResponseStatus()), toResponseFromCache(existing.get()));
      }
      throw new ApiException("CONFLICT", "idempotency key already used with a different request payload");
    }

    Invoice invoice = invoiceRepository.findByIdForUpdate(invoiceId)
        .orElseThrow(() -> new ApiException("NOT_FOUND", "invoice not found: " + invoiceId));

    UUID apiKeyCustomerId = getCustomerIdFromRequest();
    if (apiKeyCustomerId != null && !apiKeyCustomerId.equals(invoice.getCustomerId())) {
      throw new ApiException("FORBIDDEN", "customer does not own this invoice");
    }

    if (invoice.getStatus() != Status.OPEN) {
      throw new ApiException("BAD_REQUEST", "invoice is not in OPEN status: " + invoiceId);
    }

    Customer customer = customerRepository.findById(invoice.getCustomerId())
        .orElseThrow(() -> new ApiException("NOT_FOUND", "customer not found: " + invoice.getCustomerId()));

    PaymentGatewaySimulator.PaymentResult result;
    try {
      result = paymentGatewaySimulator.simulate(customer.getEmail(), invoice.getAmountCents());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new ApiException("INTERNAL_SERVER_ERROR", "payment simulation interrupted");
    }

    PaymentStatus paymentStatus = result == PaymentGatewaySimulator.PaymentResult.SUCCEEDED
        ? PaymentStatus.SUCCEEDED : PaymentStatus.FAILED;

    Integer httpStatus = paymentStatus == PaymentStatus.SUCCEEDED ? 200 : 402;

    if (paymentStatus == PaymentStatus.SUCCEEDED) {
      invoice.setStatus(Status.PAID);
    }

    Payment payment = new Payment();
    payment.setInvoiceId(invoiceId);
    payment.setCustomerId(invoice.getCustomerId());
    payment.setAmountCents(invoice.getAmountCents());
    payment.setStatus(paymentStatus);
    payment.setIdempotencyKey(idempotencyKey);
    Payment savedPayment = paymentRepository.save(payment);

    invoiceRepository.save(invoice);

    WebhookEvent webhookEvent = new WebhookEvent();
    webhookEvent.setCustomerId(invoice.getCustomerId());
    webhookEvent.setEventType(paymentStatus == PaymentStatus.SUCCEEDED
        ? WebhookEvent.EventType.INVOICE_PAID : WebhookEvent.EventType.INVOICE_PAYMENT_FAILED);
    webhookEvent.setPayload(buildWebhookPayload(savedPayment, invoice));
    webhookEvent.setTargetUrl(customer.getWebhookUrl());
    webhookEvent.setStatus(WebhookEvent.Status.PENDING);
    webhookEvent.setAttemptCount(0);
    webhookEvent.setNextRetryAt(LocalDateTime.now());
    webhookEventRepository.save(webhookEvent);

    IdempotencyKey idem = new IdempotencyKey();
    idem.setKey(idempotencyKey);
    idem.setRequestHash(requestHash);
    idem.setResponseStatus(httpStatus);
    idem.setResponseBody(buildResponseBody(savedPayment, invoice));
    idem.setCreatedAt(LocalDateTime.now());
    idem.setExpiresAt(LocalDateTime.now().plus(24, ChronoUnit.HOURS));
    idempotencyKeyRepository.save(idem);

    saveToRedis(idempotencyKey, requestHash, idem);

    PaymentResponse response = new PaymentResponse(
        savedPayment.getId(),
        savedPayment.getInvoiceId(),
        savedPayment.getCustomerId(),
        savedPayment.getAmountCents(),
        savedPayment.getStatus(),
        savedPayment.getIdempotencyKey(),
        savedPayment.getCreatedAt());

    return new PayOutcome(HttpStatus.valueOf(httpStatus), response);
  }

  private UUID getCustomerIdFromRequest() {
    var attrs = RequestContextHolder.currentRequestAttributes();
    if (attrs == null) {
      return null;
    }
    Object customerId = attrs.getAttribute("billing.customerId", 0);
    if (customerId instanceof UUID) {
      return (UUID) customerId;
    }
    if (customerId instanceof String) {
      try {
        return UUID.fromString((String) customerId);
      } catch (IllegalArgumentException e) {
        return null;
      }
    }
    return null;
  }

  private Optional<IdempotencyKey> checkRedis(String idempotencyKey, String requestHash) {
    String redisKey = REDIS_KEY_PREFIX + idempotencyKey;
    String value = redisTemplate.opsForValue().get(redisKey);
    if (value == null) {
      return Optional.empty();
    }
    IdempotencyKey idem = parseIdempotencyKey(value);
    if (idem != null && idem.getRequestHash().equals(requestHash)) {
      return Optional.of(idem);
    }
    return Optional.empty();
  }

  private String hashRequest(UUID invoiceId, String idempotencyKey, PayRequest request) {
    String input = invoiceId + ":" + idempotencyKey + ":" + (request != null && request.amountCents() != null ? request.amountCents() : "");
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
      return Base64.getEncoder().encodeToString(hash);
    } catch (NoSuchAlgorithmException e) {
      throw new ApiException("INTERNAL_SERVER_ERROR", "hash algorithm unavailable");
    }
  }

  private PaymentResponse toResponseFromCache(IdempotencyKey idem) {
    return new PaymentResponse(
        UUID.fromString(extractJsonField(idem.getResponseBody(), "paymentId")),
        UUID.fromString(extractJsonField(idem.getResponseBody(), "invoiceId")),
        null,
        Long.valueOf(extractJsonField(idem.getResponseBody(), "amountCents")),
        PaymentStatus.valueOf(extractJsonField(idem.getResponseBody(), "status")),
        null,
        null);
  }

  private String buildResponseBody(Payment payment, Invoice invoice) {
    return "{\"paymentId\":\"" + payment.getId() + "\",\"invoiceId\":\"" + invoice.getId() +
        "\",\"status\":\"" + payment.getStatus() + "\",\"amountCents\":" + payment.getAmountCents() + "}";
  }

  private String buildWebhookPayload(Payment payment, Invoice invoice) {
    String eventType = payment.getStatus() == PaymentStatus.SUCCEEDED ? "succeeded" : "failed";
    return "{\"event\":\"payment.\"" + eventType + "\",\"invoiceId\":\"" + invoice.getId() + "\",\"paymentId\":\"" + payment.getId() + "\",\"amountCents\":" + payment.getAmountCents() + ",\"status\":\"" + payment.getStatus() + "\"}";
  }

  private void saveToRedis(String idempotencyKey, String requestHash, IdempotencyKey idem) {
    String redisKey = REDIS_KEY_PREFIX + idempotencyKey;
    String json = "{\"key\":\"" + idem.getKey() + "\",\"requestHash\":\"" + idem.getRequestHash() +
        "\",\"responseStatus\":" + idem.getResponseStatus() + ",\"responseBody\":\"" + escape(idem.getResponseBody()) +
        "\",\"expiresAt\":\"" + idem.getExpiresAt() + "\"}";
    redisTemplate.opsForValue().set(redisKey, json, java.time.Duration.ofHours(24));
  }

  private String escape(String s) {
    return s.replace("\\", "\\\\").replace("\"", "\\\"");
  }

  private String extractJsonField(String json, String field) {
    String quotedPattern = "\"" + field + "\":\"";
    int start = json.indexOf(quotedPattern);
    if (start >= 0) {
      start += quotedPattern.length();
      int end = json.indexOf("\"", start);
      return end < 0 ? "" : json.substring(start, end);
    }
    String numericPattern = "\"" + field + "\":";
    start = json.indexOf(numericPattern);
    if (start >= 0) {
      start += numericPattern.length();
      int endComma = json.indexOf(",", start);
      int endBrace = json.indexOf("}", start);
      int end;
      if (endComma < 0) {
        end = endBrace;
      } else if (endBrace < 0) {
        end = endComma;
      } else {
        end = Math.min(endComma, endBrace);
      }
      return end < 0 ? json.substring(start) : json.substring(start, end);
    }
    return "";
  }

  private IdempotencyKey parseIdempotencyKey(String json) {
    try {
      IdempotencyKey idem = new IdempotencyKey();
      idem.setKey(extractJsonField(json, "key"));
      idem.setRequestHash(extractJsonField(json, "requestHash"));
      idem.setResponseStatus(Integer.parseInt(extractJsonField(json, "responseStatus")));
      idem.setResponseBody(extractJsonField(json, "responseBody"));
      return idem;
    } catch (Exception e) {
      return null;
    }
  }
}