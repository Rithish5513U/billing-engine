package com.rithish.billing.service;

import com.rithish.billing.dto.CustomerRequest;
import com.rithish.billing.dto.CustomerResponse;
import com.rithish.billing.entity.Customer;
import com.rithish.billing.exception.ApiException;
import com.rithish.billing.repository.CustomerRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CustomerService {

  private static final String API_KEY_PREFIX = "sk_live_";
  private static final SecureRandom secureRandom = new SecureRandom();
  private static final int MAX_API_KEY_RETRIES = 10;

  private final CustomerRepository customerRepository;

  @Transactional
  public CustomerResponse createCustomer(CustomerRequest request) {
    if (customerRepository.existsByEmail(request.email())) {
      throw new ApiException("CONFLICT", "customer with email " + request.email() + " already exists");
    }

    String rawApiKey = generateUniqueApiKey();
    String apiKeyHash = sha256(rawApiKey);

    Customer customer = new Customer();
    customer.setEmail(request.email());
    customer.setName(request.name());
    customer.setApiKeyHash(apiKeyHash);
    customer.setWebhookUrl(request.webhookUrl());
    customer.setWebhookSecret(request.webhookSecret());

    Customer saved = customerRepository.save(customer);

    return new CustomerResponse(
        saved.getId(),
        saved.getEmail(),
        saved.getName(),
        rawApiKey,
        saved.getCreatedAt());
  }

  @Transactional(readOnly = true)
  public CustomerResponse getCustomer(UUID id) {
    Customer customer = customerRepository
        .findById(id)
        .orElseThrow(() -> new ApiException("NOT_FOUND", "customer not found: " + id));

    return new CustomerResponse(
        customer.getId(),
        customer.getEmail(),
        customer.getName(),
        null,
        customer.getCreatedAt());
  }

  @Transactional(readOnly = true)
  public CustomerResponse getCustomerByCallerId(UUID callerCustomerId) {
    if (callerCustomerId == null) {
      throw new ApiException("UNAUTHORIZED", "missing authentication");
    }
    Customer customer = customerRepository
        .findById(callerCustomerId)
        .orElseThrow(() -> new ApiException("NOT_FOUND", "customer not found: " + callerCustomerId));

    return new CustomerResponse(
        customer.getId(),
        customer.getEmail(),
        customer.getName(),
        null,
        customer.getCreatedAt());
  }

  private String generateUniqueApiKey() {
    for (int i = 0; i < MAX_API_KEY_RETRIES; i++) {
      String rawApiKey = generateApiKey();
      String apiKeyHash = sha256(rawApiKey);
      if (!customerRepository.existsByApiKeyHash(apiKeyHash)) {
        return rawApiKey;
      }
    }
    throw new ApiException("INTERNAL_SERVER_ERROR", "unable to generate a unique API key after " + MAX_API_KEY_RETRIES + " attempts");
  }

  private String generateApiKey() {
    byte[] randomBytes = new byte[24];
    secureRandom.nextBytes(randomBytes);
    return API_KEY_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
  }

  private String sha256(String input) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
      return Base64.getEncoder().encodeToString(hash);
    } catch (NoSuchAlgorithmException e) {
      throw new ApiException("INTERNAL_SERVER_ERROR", "hash algorithm unavailable");
    }
  }
}