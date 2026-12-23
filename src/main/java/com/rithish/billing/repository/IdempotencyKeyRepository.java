package com.rithish.billing.repository;

import com.rithish.billing.entity.IdempotencyKey;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface IdempotencyKeyRepository extends JpaRepository<IdempotencyKey, String> {

  Optional<IdempotencyKey> findByKey(String key);
}
