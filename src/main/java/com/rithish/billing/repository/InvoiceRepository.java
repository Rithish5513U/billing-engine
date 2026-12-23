package com.rithish.billing.repository;

import com.rithish.billing.entity.Invoice;
import com.rithish.billing.entity.Invoice.Status;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {

  List<Invoice> findByCustomerIdAndStatus(UUID customerId, Status status);

  @Query("SELECT i FROM Invoice i WHERE i.subscriptionId = :subscriptionId")
  List<Invoice> findBySubscriptionId(@Param("subscriptionId") UUID subscriptionId);

  boolean existsByCustomerIdAndStatus(UUID customerId, Status status);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT i FROM Invoice i WHERE i.id = :id")
  Optional<Invoice> findByIdForUpdate(@Param("id") UUID id);
}
