package com.rithish.billing.dto;

import java.time.LocalDateTime;
import java.util.UUID;
import com.rithish.billing.entity.Payment.PaymentStatus;
import org.springframework.http.HttpStatus;

public record PayOutcome(HttpStatus status, PaymentResponse response) {}
