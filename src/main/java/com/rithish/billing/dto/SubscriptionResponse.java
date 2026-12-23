package com.rithish.billing.dto;

import java.time.LocalDateTime;
import java.util.UUID;
import com.rithish.billing.entity.Subscription.Status;

public record SubscriptionResponse(
    UUID id,
    UUID customerId,
    UUID planId,
    Status status,
    LocalDateTime currentPeriodStart,
    LocalDateTime currentPeriodEnd,
    Long version) {}
