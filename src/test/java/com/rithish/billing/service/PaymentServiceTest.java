package com.rithish.billing.service;

import com.rithish.billing.dto.PayOutcome;
import com.rithish.billing.dto.PayRequest;
import com.rithish.billing.dto.PaymentResponse;
import com.rithish.billing.entity.Customer;
import com.rithish.billing.entity.IdempotencyKey;
import com.rithish.billing.entity.Invoice;
import com.rithish.billing.entity.Payment;
import com.rithish.billing.entity.Payment.PaymentStatus;
import com.rithish.billing.entity.WebhookEvent;
import com.rithish.billing.exception.ApiException;
import com.rithish.billing.repository.CustomerRepository;
import com.rithish.billing.repository.IdempotencyKeyRepository;
import com.rithish.billing.repository.InvoiceRepository;
import com.rithish.billing.repository.PaymentRepository;
import com.rithish.billing.repository.WebhookEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.http.HttpStatus;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

  @Mock
  private InvoiceRepository invoiceRepository;

  @Mock
  private PaymentRepository paymentRepository;

  @Mock
  private IdempotencyKeyRepository idempotencyKeyRepository;

  @Mock
  private CustomerRepository customerRepository;

  @Mock
  private StringRedisTemplate redisTemplate;

  @Mock
  private ValueOperations<String, String> valueOps;

  @Mock
  private ZSetOperations<String, String> zSetOps;

  @Mock
  private PaymentGatewaySimulator paymentGatewaySimulator;

  @Mock
  private WebhookEventRepository webhookEventRepository;

  @InjectMocks
  private PaymentService paymentService;

  private UUID invoiceId;
  private UUID customerId;
  private UUID callerCustomerId;
  private String idempotencyKey;
  private PayRequest payRequest;
  private Invoice invoice;
  private Customer customer;

  @BeforeEach
  void setUp() {
    invoiceId = UUID.randomUUID();
    customerId = UUID.randomUUID();
    callerCustomerId = customerId;
    idempotencyKey = "idem-key-123";
    payRequest = new PayRequest(1000L);

    invoice = new Invoice();
    invoice.setId(invoiceId);
    invoice.setCustomerId(customerId);
    invoice.setAmountCents(1000L);
    invoice.setStatus(Invoice.Status.OPEN);
    invoice.setDueDate(LocalDateTime.now().plusDays(7));

    customer = new Customer();
    customer.setId(customerId);
    customer.setEmail("test@example.com");
    customer.setWebhookUrl("https://example.com/webhook");
    customer.setWebhookSecret("secret-key");

    lenient().when(redisTemplate.opsForZSet()).thenReturn(zSetOps);
    lenient().when(redisTemplate.opsForValue()).thenReturn(valueOps);
  }

  @Test
  void shouldCreatePaymentAndMarkInvoicePaidWhenFirstRequest() throws Exception {
    when(idempotencyKeyRepository.findByKey(idempotencyKey)).thenReturn(Optional.empty());
    when(invoiceRepository.findByIdForUpdate(invoiceId)).thenReturn(Optional.of(invoice));
    when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
    when(paymentGatewaySimulator.simulate("test@example.com", 1000L))
        .thenReturn(PaymentGatewaySimulator.PaymentResult.SUCCEEDED);

    Payment savedPayment = new Payment();
    savedPayment.setId(UUID.randomUUID());
    savedPayment.setInvoiceId(invoiceId);
    savedPayment.setCustomerId(customerId);
    savedPayment.setAmountCents(1000L);
    savedPayment.setStatus(PaymentStatus.SUCCEEDED);
    savedPayment.setIdempotencyKey(idempotencyKey);
    savedPayment.setCreatedAt(LocalDateTime.now());
    when(paymentRepository.save(any(Payment.class))).thenReturn(savedPayment);
    lenient().when(idempotencyKeyRepository.save(any(IdempotencyKey.class))).thenAnswer(inv -> inv.getArgument(0));
    lenient().when(webhookEventRepository.save(any(WebhookEvent.class))).thenAnswer(inv -> inv.getArgument(0));

    PayOutcome outcome = paymentService.payInvoice(invoiceId, idempotencyKey, payRequest, callerCustomerId);

    assertThat(outcome.status()).isEqualTo(HttpStatus.OK);
    assertThat(outcome.response().status()).isEqualTo(PaymentStatus.SUCCEEDED);
    assertThat(invoice.getStatus()).isEqualTo(Invoice.Status.PAID);
    verify(paymentRepository).save(any(Payment.class));
    verify(idempotencyKeyRepository).save(any(IdempotencyKey.class));
    verify(webhookEventRepository).save(any(WebhookEvent.class));
  }

  @Test
  void shouldReturnCachedResponseOnIdempotentReplay() throws Exception {
    String expectedHash = computeHash(invoiceId, idempotencyKey, payRequest);
    IdempotencyKey cached = new IdempotencyKey();
    cached.setKey(idempotencyKey);
    cached.setRequestHash(expectedHash);
    cached.setResponseStatus(200);
    cached.setResponseBody("{\"paymentId\":\"" + UUID.randomUUID() + "\",\"invoiceId\":\"" + invoiceId +
        "\",\"status\":\"SUCCEEDED\",\"amountCents\":1000}");

    lenient().when(idempotencyKeyRepository.findByKey(idempotencyKey)).thenReturn(Optional.of(cached));

    PayOutcome outcome = paymentService.payInvoice(invoiceId, idempotencyKey, payRequest, callerCustomerId);

    assertThat(outcome.status()).isEqualTo(HttpStatus.OK);
    verify(invoiceRepository, never()).findByIdForUpdate(any());
    verify(paymentRepository, never()).save(any());
  }

  private String computeHash(UUID invoiceId, String idempotencyKey, PayRequest request) throws NoSuchAlgorithmException {
    String input = invoiceId + ":" + idempotencyKey + ":" + (request != null && request.amountCents() != null ? request.amountCents() : "");
    MessageDigest digest = MessageDigest.getInstance("SHA-256");
    byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
    return Base64.getEncoder().encodeToString(hash);
  }

  @Test
  void shouldThrowConflictOnSameKeyDifferentPayload() {
    IdempotencyKey existing = new IdempotencyKey();
    existing.setKey(idempotencyKey);
    existing.setRequestHash("different-hash");
    existing.setResponseStatus(200);
    existing.setResponseBody("{}");

    when(idempotencyKeyRepository.findByKey(idempotencyKey)).thenReturn(Optional.of(existing));

    assertThatThrownBy(() -> paymentService.payInvoice(invoiceId, idempotencyKey, payRequest, callerCustomerId))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("CONFLICT"));
  }

  @Test
  void shouldAcquirePessimisticWriteLockOnInvoice() throws Exception {
    when(idempotencyKeyRepository.findByKey(idempotencyKey)).thenReturn(Optional.empty());
    when(invoiceRepository.findByIdForUpdate(invoiceId)).thenReturn(Optional.of(invoice));
    when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
    when(paymentGatewaySimulator.simulate(anyString(), any(Long.class)))
        .thenReturn(PaymentGatewaySimulator.PaymentResult.SUCCEEDED);

    Payment savedPayment = new Payment();
    savedPayment.setId(UUID.randomUUID());
    savedPayment.setStatus(PaymentStatus.SUCCEEDED);
    when(paymentRepository.save(any(Payment.class))).thenReturn(savedPayment);
    lenient().when(idempotencyKeyRepository.save(any(IdempotencyKey.class))).thenAnswer(inv -> inv.getArgument(0));
    lenient().when(webhookEventRepository.save(any(WebhookEvent.class))).thenAnswer(inv -> inv.getArgument(0));

    paymentService.payInvoice(invoiceId, idempotencyKey, payRequest, callerCustomerId);

    ArgumentCaptor<UUID> idCaptor = ArgumentCaptor.forClass(UUID.class);
    verify(invoiceRepository).findByIdForUpdate(idCaptor.capture());
    assertThat(idCaptor.getValue()).isEqualTo(invoiceId);
  }

  @Test
  void shouldReturn402WhenPaymentGatewaySimulatorFails() throws Exception {
    when(idempotencyKeyRepository.findByKey(idempotencyKey)).thenReturn(Optional.empty());
    when(invoiceRepository.findByIdForUpdate(invoiceId)).thenReturn(Optional.of(invoice));
    when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
    when(paymentGatewaySimulator.simulate("test@example.com", 1000L))
        .thenReturn(PaymentGatewaySimulator.PaymentResult.FAILED);

    Payment savedPayment = new Payment();
    savedPayment.setId(UUID.randomUUID());
    savedPayment.setStatus(PaymentStatus.FAILED);
    when(paymentRepository.save(any(Payment.class))).thenReturn(savedPayment);
    lenient().when(idempotencyKeyRepository.save(any(IdempotencyKey.class))).thenAnswer(inv -> inv.getArgument(0));
    lenient().when(webhookEventRepository.save(any(WebhookEvent.class))).thenAnswer(inv -> inv.getArgument(0));

    PayOutcome outcome = paymentService.payInvoice(invoiceId, idempotencyKey, payRequest, callerCustomerId);

    assertThat(outcome.status()).isEqualTo(HttpStatus.valueOf(402));
    assertThat(outcome.response().status()).isEqualTo(PaymentStatus.FAILED);
    assertThat(invoice.getStatus()).isEqualTo(Invoice.Status.OPEN);
  }

  @Test
  void shouldThrowNotFoundWhenInvoiceDoesNotExist() {
    when(idempotencyKeyRepository.findByKey(idempotencyKey)).thenReturn(Optional.empty());
    when(invoiceRepository.findByIdForUpdate(invoiceId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> paymentService.payInvoice(invoiceId, idempotencyKey, payRequest, callerCustomerId))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("NOT_FOUND"));
  }

  @Test
  void shouldThrowForbiddenWhenCallerDoesNotOwnInvoice() {
    UUID otherCustomerId = UUID.randomUUID();
    UUID otherCallerId = UUID.randomUUID();

    when(idempotencyKeyRepository.findByKey(idempotencyKey)).thenReturn(Optional.empty());
    when(invoiceRepository.findByIdForUpdate(invoiceId)).thenReturn(Optional.of(invoice));

    assertThatThrownBy(() -> paymentService.payInvoice(invoiceId, idempotencyKey, payRequest, otherCallerId))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("FORBIDDEN"));
  }
}