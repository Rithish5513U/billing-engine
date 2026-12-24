package com.rithish.billing.worker;

import com.rithish.billing.entity.WebhookEvent;
import com.rithish.billing.entity.WebhookEvent.Status;
import com.rithish.billing.repository.CustomerRepository;
import com.rithish.billing.repository.WebhookEventRepository;
import com.rithish.billing.security.HmacSigner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WebhookDispatcherWorkerTest {

  @Mock
  private WebhookEventRepository webhookEventRepository;

  @Mock
  private CustomerRepository customerRepository;

  @Mock
  private HmacSigner hmacSigner;

  @Mock
  private RestTemplate restTemplate;

  private WebhookDispatcherWorker worker;
  private UUID customerId;
  private WebhookEvent event;

  @BeforeEach
  void setUp() {
    worker = new WebhookDispatcherWorker(webhookEventRepository, customerRepository, hmacSigner, restTemplate);
    customerId = UUID.randomUUID();

    event = new WebhookEvent();
    event.setId(UUID.randomUUID());
    event.setCustomerId(customerId);
    event.setEventType(WebhookEvent.EventType.INVOICE_PAID);
    event.setPayload("{\"invoiceId\":\"inv-1\",\"amountCents\":1000}");
    event.setTargetUrl("https://example.com/webhook");
    event.setStatus(Status.PENDING);
    event.setAttemptCount(0);
    event.setNextRetryAt(LocalDateTime.now());
  }

  @Test
  void shouldMarkDeliveredOnSuccessfulHttpResponse() {
    CustomerStub customerWithSecret = new CustomerStub(customerId);
    customerWithSecret.setWebhookUrl("https://example.com/webhook");
    customerWithSecret.setWebhookSecret("my-secret");

    lenient().when(webhookEventRepository.findPendingDue(eq(Status.PENDING), any()))
        .thenReturn(List.of(event));
    lenient().when(customerRepository.findById(customerId)).thenReturn(java.util.Optional.of(customerWithSecret));
    lenient().when(hmacSigner.sign(anyString(), anyString())).thenReturn("signature-123");
    when(restTemplate.postForEntity(eq(event.getTargetUrl()), any(HttpEntity.class), any(Class.class)))
        .thenReturn(ResponseEntity.ok("OK"));

    worker.dispatchPendingWebhooks();

    verify(webhookEventRepository).save(event);
    assertThat(event.getStatus()).isEqualTo(Status.DELIVERED);
    assertThat(event.getLastError()).isNull();
  }

  @Test
  void shouldIncrementAttemptAndRetryOnFailure() {
    CustomerStub customerWithSecret = new CustomerStub(customerId);
    customerWithSecret.setWebhookUrl("https://example.com/webhook");
    customerWithSecret.setWebhookSecret("my-secret");

    lenient().when(webhookEventRepository.findPendingDue(eq(Status.PENDING), any()))
        .thenReturn(List.of(event));
    lenient().when(customerRepository.findById(customerId)).thenReturn(java.util.Optional.of(customerWithSecret));
    lenient().when(hmacSigner.sign(anyString(), anyString())).thenReturn("signature-123");
    when(restTemplate.postForEntity(eq(event.getTargetUrl()), any(HttpEntity.class), any(Class.class)))
        .thenThrow(new RuntimeException("connection refused"));

    worker.dispatchPendingWebhooks();

    verify(webhookEventRepository).save(event);
    assertThat(event.getAttemptCount()).isEqualTo(1);
    assertThat(event.getStatus()).isEqualTo(Status.PENDING);
    assertThat(event.getNextRetryAt()).isAfter(LocalDateTime.now());
    assertThat(event.getLastError()).contains("connection refused");
  }

  @Test
  void shouldMarkDeadAfterFiveFailures() {
    event.setAttemptCount(4);
    event.setNextRetryAt(LocalDateTime.now());

    CustomerStub customerWithSecret = new CustomerStub(customerId);
    customerWithSecret.setWebhookUrl("https://example.com/webhook");
    customerWithSecret.setWebhookSecret("my-secret");

    lenient().when(webhookEventRepository.findPendingDue(eq(Status.PENDING), any()))
        .thenReturn(List.of(event));
    lenient().when(customerRepository.findById(customerId)).thenReturn(java.util.Optional.of(customerWithSecret));
    lenient().when(hmacSigner.sign(anyString(), anyString())).thenReturn("signature-123");
    when(restTemplate.postForEntity(eq(event.getTargetUrl()), any(HttpEntity.class), any(Class.class)))
        .thenThrow(new RuntimeException("connection refused"));

    worker.dispatchPendingWebhooks();

    verify(webhookEventRepository).save(event);
    assertThat(event.getAttemptCount()).isEqualTo(5);
    assertThat(event.getStatus()).isEqualTo(Status.DEAD);
    assertThat(event.getLastError()).contains("connection refused");
  }

  @Test
  void shouldMarkDeadWhenNoWebhookUrlOrSecret() {
    CustomerStub customerNoUrl = new CustomerStub(customerId);
    customerNoUrl.setWebhookUrl(null);
    customerNoUrl.setWebhookSecret("secret");

    event.setAttemptCount(0);
    event.setTargetUrl(null);
    lenient().when(webhookEventRepository.findPendingDue(eq(Status.PENDING), any()))
        .thenReturn(List.of(event));
    lenient().when(customerRepository.findById(customerId)).thenReturn(java.util.Optional.of(customerNoUrl));

    worker.dispatchPendingWebhooks();

    assertThat(event.getStatus()).isEqualTo(Status.DEAD);
    assertThat(event.getLastError()).contains("missing webhook url or secret");
  }

  @Test
  void shouldDoNothingWhenNoPendingEvents() {
    lenient().when(webhookEventRepository.findPendingDue(eq(Status.PENDING), any()))
        .thenReturn(List.of());

    worker.dispatchPendingWebhooks();

    verify(webhookEventRepository, never()).save(any());
  }

  private static class CustomerStub extends com.rithish.billing.entity.Customer {
    CustomerStub(UUID id) {
      setId(id);
    }

    @Override
    public void setWebhookUrl(String webhookUrl) {
      super.setWebhookUrl(webhookUrl);
    }

    @Override
    public void setWebhookSecret(String webhookSecret) {
      super.setWebhookSecret(webhookSecret);
    }
  }
}
