package com.rithish.billing.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record CustomerRequest(
    @Email(message = "email must be a valid email address") @NotBlank(message = "email is required")
    String email,
    @NotBlank(message = "name is required") String name,
    String webhookUrl,
    String webhookSecret) {}