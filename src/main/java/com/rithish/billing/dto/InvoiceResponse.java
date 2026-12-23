package com.rithish.billing.dto;

import java.time.LocalDateTime;
import java.util.UUID;
import com.rithish.billing.entity.Invoice.Status;

public record InvoiceResponse(
    UUID id,
    UUID subscriptionId,
    UUID customerId,
    Long amountCents,
    Status status,
    LocalDateTime dueDate,
    Long version) {}
