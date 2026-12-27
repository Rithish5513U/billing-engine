package com.rithish.billing.entity;

import java.time.LocalDateTime;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "invoices", indexes = {
    @Index(name = "idx_invoices_customer_status", columnList = "customer_id, status"),
    @Index(name = "idx_invoices_subscription", columnList = "subscription_id")
})
@Getter
@Setter
public class Invoice {

  public enum Status {
    OPEN,
    PAID,
    VOID
  }

  @Id
  @GeneratedValue
  @JdbcTypeCode(SqlTypes.UUID)
  @Column(columnDefinition = "uuid")
  private UUID id;

  @Column(name = "subscription_id", nullable = false)
  private UUID subscriptionId;

  @Column(name = "customer_id", nullable = false)
  private UUID customerId;

  @Column(name = "amount_cents", nullable = false)
  private Long amountCents;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private Status status = Status.OPEN;

  @Column(name = "due_date", nullable = false)
  @NotNull(message = "due_date is required")
  private LocalDateTime dueDate;

  @Version
  @Column(name = "version")
  private Long version;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private LocalDateTime createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at")
  private LocalDateTime updatedAt;
}
