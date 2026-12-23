package com.rithish.billing.repository;

import com.rithish.billing.entity.Plan;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PlanRepository extends JpaRepository<Plan, UUID> {

  Optional<Plan> findByCode(String code);

  boolean existsByCode(String code);
}
