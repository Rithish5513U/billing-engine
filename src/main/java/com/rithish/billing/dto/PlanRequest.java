package com.rithish.billing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import com.rithish.billing.entity.Plan.BillingCycle;

public record PlanRequest(
    @NotBlank(message = "code is required") String code,
    @NotBlank(message = "name is required") String name,
    @Positive(message = "price_cents must be positive") Long priceCents,
    BillingCycle billingCycle,
    Boolean active) {}
