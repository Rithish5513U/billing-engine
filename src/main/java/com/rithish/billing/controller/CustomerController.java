package com.rithish.billing.controller;

import com.rithish.billing.dto.CustomerRequest;
import com.rithish.billing.dto.CustomerResponse;
import com.rithish.billing.exception.ApiException;
import com.rithish.billing.service.CustomerService;
import jakarta.servlet.http.HttpServletRequest;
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

  private final CustomerService customerService;

  public CustomerController(CustomerService customerService) {
    this.customerService = customerService;
  }

  private UUID getCallerCustomerId(HttpServletRequest request) {
    Object attr = request.getAttribute("billing.customerId");
    if (attr instanceof UUID) {
      return (UUID) attr;
    }
    if (attr instanceof String) {
      try {
        return UUID.fromString((String) attr);
      } catch (IllegalArgumentException e) {
        return null;
      }
    }
    return null;
  }

  @PostMapping
  public ResponseEntity<CustomerResponse> createCustomer(@Valid @RequestBody CustomerRequest request) {
    CustomerResponse response = customerService.createCustomer(request);
    return ResponseEntity.status(HttpStatus.CREATED).body(response);
  }

  @GetMapping("/{id}")
  public ResponseEntity<CustomerResponse> getCustomer(@PathVariable UUID id) {
    CustomerResponse response = customerService.getCustomer(id);
    return ResponseEntity.ok(response);
  }

  @GetMapping("/me")
  public ResponseEntity<CustomerResponse> getMyCustomer(HttpServletRequest request) {
    UUID callerCustomerId = getCallerCustomerId(request);
    CustomerResponse response = customerService.getCustomerByCallerId(callerCustomerId);
    return ResponseEntity.ok(response);
  }
}