package com.rithish.billing.dto;

import java.util.UUID;
import com.rithish.billing.entity.Plan.BillingCycle;

public record PlanResponse(
    UUID id, String code, String name, Long priceCents, BillingCycle billingCycle, Boolean active) {}
