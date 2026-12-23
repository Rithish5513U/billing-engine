package com.rithish.billing.dto;

import java.time.LocalDateTime;
import java.util.UUID;
import com.rithish.billing.entity.Payment.PaymentStatus;

public record PaymentResponse(
    UUID id,
    UUID invoiceId,
    UUID customerId,
    Long amountCents,
    PaymentStatus status,
    String idempotencyKey,
    LocalDateTime createdAt) {}
