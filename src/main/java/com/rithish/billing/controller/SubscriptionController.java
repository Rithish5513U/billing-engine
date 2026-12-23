package com.rithish.billing.controller;

import com.rithish.billing.dto.SubscriptionResponse;
import com.rithish.billing.dto.SubscriptionRequest;
import com.rithish.billing.dto.UpgradeSubscriptionRequest;
import com.rithish.billing.service.SubscriptionService;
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

  @PostMapping
  public ResponseEntity<SubscriptionResponse> createSubscription(@Valid @RequestBody SubscriptionRequest request) {
    SubscriptionResponse response = subscriptionService.createSubscription(request.customerId(), request.planId());
    return ResponseEntity.status(HttpStatus.CREATED).body(response);
  }

  @PostMapping("/{id}/upgrade")
  public ResponseEntity<SubscriptionResponse> upgradeSubscription(
      @PathVariable UUID id,
      @Valid @RequestBody UpgradeSubscriptionRequest request) {
    SubscriptionResponse response = subscriptionService.upgradeSubscription(id, request.planId());
    return ResponseEntity.ok(response);
  }

  @PostMapping("/{id}/cancel")
  public ResponseEntity<SubscriptionResponse> cancelSubscription(@PathVariable UUID id) {
    SubscriptionResponse response = subscriptionService.cancelSubscription(id);
    return ResponseEntity.ok(response);
  }
}
