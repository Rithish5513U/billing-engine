package com.rithish.billing.worker;

import com.rithish.billing.entity.WebhookEvent;
import com.rithish.billing.entity.WebhookEvent.Status;
import com.rithish.billing.repository.CustomerRepository;
import com.rithish.billing.repository.WebhookEventRepository;
import com.rithish.billing.security.HmacSigner;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.client.RestClientException;

@Component
@RequiredArgsConstructor
@Slf4j
public class WebhookDispatcherWorker {

  private static final int[] BACKOFF_SECONDS = {10, 30, 120, 600};
  private static final int MAX_ATTEMPTS = 5;

  private final WebhookEventRepository webhookEventRepository;
  private final CustomerRepository customerRepository;
  private final HmacSigner hmacSigner;
  private final RestTemplate restTemplate;

  @Scheduled(fixedDelayString = "${webhook.dispatcher.fixed-delay-ms:5000}")
  public void dispatchPendingWebhooks() {
    List<WebhookEvent> due = webhookEventRepository.findPendingDue(Status.PENDING, LocalDateTime.now());
    for (WebhookEvent event : due) {
      dispatch(event);
    }
  }

  @Transactional
  public void dispatch(WebhookEvent event) {
    event.setAttemptCount(event.getAttemptCount() + 1);

    try {
      String secret = customerRepository.findById(event.getCustomerId())
          .map(c -> c.getWebhookSecret())
          .orElse(null);

      if (event.getTargetUrl() == null || secret == null) {
        markDead(event, "missing webhook url or secret");
        webhookEventRepository.save(event);
        return;
      }

      String signature = hmacSigner.sign(event.getPayload(), secret);

      HttpHeaders headers = new HttpHeaders();
      headers.setContentType(MediaType.APPLICATION_JSON);
      headers.set("X-Billing-Signature", signature);

      HttpEntity<String> request = new HttpEntity<>(event.getPayload(), headers);
      ResponseEntity<String> response = restTemplate.postForEntity(event.getTargetUrl(), request, String.class);

      if (response.getStatusCode().is2xxSuccessful()) {
        event.setStatus(Status.DELIVERED);
        event.setLastError(null);
      } else {
        handleFailure(event, "HTTP " + response.getStatusCode());
      }
    } catch (RestClientException e) {
      handleFailure(event, "connection error: " + e.getMessage());
    } catch (Exception e) {
      handleFailure(event, "unexpected error: " + e.getMessage());
    }

    webhookEventRepository.save(event);
  }

  private void handleFailure(WebhookEvent event, String error) {
    event.setLastError(error);
    if (event.getAttemptCount() >= MAX_ATTEMPTS) {
      event.setStatus(Status.DEAD);
    } else {
      event.setStatus(Status.PENDING);
      int index = Math.min(event.getAttemptCount() - 1, BACKOFF_SECONDS.length - 1);
      event.setNextRetryAt(LocalDateTime.now().plusSeconds(BACKOFF_SECONDS[index]));
    }
  }

  private void markDead(WebhookEvent event, String error) {
    event.setStatus(Status.DEAD);
    event.setLastError(error);
  }
}