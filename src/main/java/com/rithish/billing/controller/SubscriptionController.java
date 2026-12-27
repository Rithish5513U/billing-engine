package com.rithish.billing.controller;

import com.rithish.billing.dto.SubscriptionResponse;
import com.rithish.billing.dto.SubscriptionRequest;
import com.rithish.billing.dto.UpgradeSubscriptionRequest;
import com.rithish.billing.service.SubscriptionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/subscriptions")
public class SubscriptionController {

  private final SubscriptionService subscriptionService;

  public SubscriptionController(SubscriptionService subscriptionService) {
    this.subscriptionService = subscriptionService;
  }

  private UUID getCallerCustomerId(HttpServletRequest request) {
    Object attr = request.getAttribute("billing.customerId");
    if (attr instanceof UUID) {
      return (UUID) attr;
    }
    if (attr instanceof String) {
      try {
        return UUID.fromString((String) attr);
      } catch (IllegalArgumentException e) {
        return null;
      }
    }
    return null;
  }

  @PostMapping
  public ResponseEntity<SubscriptionResponse> createSubscription(
      HttpServletRequest request,
      @Valid @RequestBody SubscriptionRequest subscriptionRequest) {
    UUID callerCustomerId = getCallerCustomerId(request);
    SubscriptionResponse response = subscriptionService.createSubscription(
        subscriptionRequest.customerId(), subscriptionRequest.planId(), callerCustomerId);
    return ResponseEntity.status(HttpStatus.CREATED).body(response);
  }

  @PostMapping("/{id}/upgrade")
  public ResponseEntity<SubscriptionResponse> upgradeSubscription(
      HttpServletRequest httpRequest,
      @PathVariable UUID id,
      @Valid @RequestBody UpgradeSubscriptionRequest upgradeRequest) {
    UUID callerCustomerId = getCallerCustomerId(httpRequest);
    SubscriptionResponse response = subscriptionService.upgradeSubscription(id, upgradeRequest.planId(), callerCustomerId);
    return ResponseEntity.ok(response);
  }

  @PostMapping("/{id}/cancel")
  public ResponseEntity<SubscriptionResponse> cancelSubscription(
      HttpServletRequest request,
      @PathVariable UUID id) {
    UUID callerCustomerId = getCallerCustomerId(request);
    SubscriptionResponse response = subscriptionService.cancelSubscription(id, callerCustomerId);
    return ResponseEntity.ok(response);
  }
}