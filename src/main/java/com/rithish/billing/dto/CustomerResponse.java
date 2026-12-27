package com.rithish.billing.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record CustomerResponse(
    UUID id, String email, String name, String apiKey, LocalDateTime createdAt) {}