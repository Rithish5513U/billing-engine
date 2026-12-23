package com.rithish.billing.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record SubscriptionRequest(
    @NotNull(message = "customerId is required") UUID customerId,
    @NotNull(message = "planId is required") UUID planId) {}
