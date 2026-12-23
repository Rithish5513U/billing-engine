package com.rithish.billing.repository;

import com.rithish.billing.entity.Subscription;
import com.rithish.billing.entity.Subscription.Status;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {

  List<Subscription> findByCustomerIdAndStatus(UUID customerId, Status status);

  Optional<Subscription> findByIdAndCustomerId(UUID id, UUID customerId);

  @Query("SELECT s FROM Subscription s WHERE s.planId = :planId")
  List<Subscription> findByPlanId(@Param("planId") UUID planId);
}
