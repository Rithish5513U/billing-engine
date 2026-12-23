package com.rithish.billing.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record UpgradeSubscriptionRequest(
    @NotNull(message = "planId is required") UUID planId) {}
