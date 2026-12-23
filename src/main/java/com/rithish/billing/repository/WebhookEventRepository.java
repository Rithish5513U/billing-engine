package com.rithish.billing.repository;

import com.rithish.billing.entity.WebhookEvent;
import com.rithish.billing.entity.WebhookEvent.Status;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface WebhookEventRepository extends JpaRepository<WebhookEvent, UUID> {

  @Query("SELECT w FROM WebhookEvent w WHERE w.status = :status AND w.nextRetryAt <= :now")
  List<WebhookEvent> findPendingDue(@Param("status") Status status, @Param("now") LocalDateTime now);
}
