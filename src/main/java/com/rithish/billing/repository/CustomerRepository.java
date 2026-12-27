package com.rithish.billing.repository;

import com.rithish.billing.entity.Customer;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CustomerRepository extends JpaRepository<Customer, UUID> {

  Optional<Customer> findByEmail(String email);

  Optional<Customer> findByApiKeyHash(String apiKeyHash);

  boolean existsByApiKeyHash(String apiKeyHash);

  boolean existsByEmail(String email);
}