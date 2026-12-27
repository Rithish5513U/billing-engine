package com.rithish.billing.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PaymentService {

  private static final String REDIS_KEY_PREFIX = "idem:";
  private static final ObjectMapper objectMapper = new ObjectMapper();

  static {
    objectMapper.registerModule(new JavaTimeModule());
    objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
  }

  private final InvoiceRepository invoiceRepository;
  private final PaymentRepository paymentRepository;
  private final IdempotencyKeyRepository idempotencyKeyRepository;
  private final CustomerRepository customerRepository;
  private final StringRedisTemplate redisTemplate;
  private final PaymentGatewaySimulator paymentGatewaySimulator;
  private final WebhookEventRepository webhookEventRepository;

  @Transactional
  public PayOutcome payInvoice(UUID invoiceId, String idempotencyKey, PayRequest request, UUID callerCustomerId) {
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

    if (callerCustomerId != null && !callerCustomerId.equals(invoice.getCustomerId())) {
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
    try {
      JsonNode node = objectMapper.readTree(idem.getResponseBody());
      return new PaymentResponse(
        UUID.fromString(node.get("paymentId").asText()),
        UUID.fromString(node.get("invoiceId").asText()),
        null,
        node.get("amountCents").asLong(),
        PaymentStatus.valueOf(node.get("status").asText()),
        null,
        null);
    } catch (Exception e) {
      throw new ApiException("INTERNAL_SERVER_ERROR", "failed to parse cached response");
    }
  }

  private String buildResponseBody(Payment payment, Invoice invoice) {
    try {
      Map<String, Object> map = new LinkedHashMap<>();
      map.put("paymentId", payment.getId());
      map.put("invoiceId", invoice.getId());
      map.put("status", payment.getStatus());
      map.put("amountCents", payment.getAmountCents());
      return objectMapper.writeValueAsString(map);
    } catch (Exception e) {
      throw new ApiException("INTERNAL_SERVER_ERROR", "failed to build response body");
    }
  }

  private String buildWebhookPayload(Payment payment, Invoice invoice) {
    try {
      Map<String, Object> map = new LinkedHashMap<>();
      map.put("event", "payment." + (payment.getStatus() == PaymentStatus.SUCCEEDED ? "succeeded" : "failed"));
      map.put("invoiceId", invoice.getId());
      map.put("paymentId", payment.getId());
      map.put("amountCents", payment.getAmountCents());
      map.put("status", payment.getStatus());
      return objectMapper.writeValueAsString(map);
    } catch (Exception e) {
      throw new ApiException("INTERNAL_SERVER_ERROR", "failed to build webhook payload");
    }
  }

  private void saveToRedis(String idempotencyKey, String requestHash, IdempotencyKey idem) {
    String redisKey = REDIS_KEY_PREFIX + idempotencyKey;
    try {
      Map<String, Object> map = new LinkedHashMap<>();
      map.put("key", idem.getKey());
      map.put("requestHash", idem.getRequestHash());
      map.put("responseStatus", idem.getResponseStatus());
      map.put("responseBody", idem.getResponseBody());
      map.put("expiresAt", idem.getExpiresAt());
      String json = objectMapper.writeValueAsString(map);
      redisTemplate.opsForValue().set(redisKey, json, java.time.Duration.ofHours(24));
    } catch (Exception e) {
      throw new ApiException("INTERNAL_SERVER_ERROR", "failed to serialize idempotency record");
    }
  }

  private IdempotencyKey parseIdempotencyKey(String json) {
    try {
      JsonNode node = objectMapper.readTree(json);
      IdempotencyKey idem = new IdempotencyKey();
      idem.setKey(node.get("key").asText());
      idem.setRequestHash(node.get("requestHash").asText());
      idem.setResponseStatus(node.get("responseStatus").asInt());
      idem.setResponseBody(node.get("responseBody").asText());
      return idem;
    } catch (Exception e) {
      return null;
    }
  }
}