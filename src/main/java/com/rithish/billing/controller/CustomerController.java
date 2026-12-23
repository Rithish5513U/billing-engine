package com.rithish.billing.controller;

import com.rithish.billing.dto.CustomerRequest;
import com.rithish.billing.dto.CustomerResponse;
import com.rithish.billing.entity.Customer;
import com.rithish.billing.exception.ApiException;
import com.rithish.billing.repository.CustomerRepository;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/customers")
public class CustomerController {

  private final CustomerRepository customerRepository;

  public CustomerController(CustomerRepository customerRepository) {
    this.customerRepository = customerRepository;
  }

  @PostMapping
  public ResponseEntity<CustomerResponse> createCustomer(@Valid @RequestBody CustomerRequest request) {
    if (customerRepository.existsByEmail(request.email())) {
      throw new ApiException("CONFLICT", "customer with email " + request.email() + " already exists");
    }
    Customer customer = new Customer();
    customer.setEmail(request.email());
    customer.setName(request.name());
    Customer saved = customerRepository.save(customer);
    return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(saved));
  }

  @GetMapping("/{id}")
  public ResponseEntity<CustomerResponse> getCustomer(@PathVariable UUID id) {
    Customer customer = customerRepository
        .findById(id)
        .orElseThrow(() -> new ApiException("NOT_FOUND", "customer not found: " + id));
    return ResponseEntity.ok(toResponse(customer));
  }

  private CustomerResponse toResponse(Customer customer) {
    return new CustomerResponse(
        customer.getId(), customer.getEmail(), customer.getName(), customer.getCreatedAt());
  }
}
