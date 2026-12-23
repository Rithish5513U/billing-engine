package com.rithish.billing.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "idempotency_keys")
@Getter
@Setter
public class IdempotencyKey {

  @Id
  @Column(length = 255)
  private String key;

  @Column(name = "request_hash", nullable = false, length = 512)
  private String requestHash;

  @Column(name = "response_status", nullable = false)
  private Integer responseStatus;

  @Column(name = "response_body", columnDefinition = "jsonb")
  private String responseBody;

  @Column(name = "created_at", nullable = false, updatable = false)
  private LocalDateTime createdAt;

  @Column(name = "expires_at", nullable = false)
  private LocalDateTime expiresAt;
}
