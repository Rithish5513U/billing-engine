package com.rithish.billing.controller;

import com.rithish.billing.dto.PaymentResponse;
import com.rithish.billing.dto.PayOutcome;
import com.rithish.billing.dto.PayRequest;
import com.rithish.billing.service.PaymentService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/invoices")
public class PaymentController {

  private final PaymentService paymentService;

  public PaymentController(PaymentService paymentService) {
    this.paymentService = paymentService;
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

  @PostMapping("/{id}/pay")
  public ResponseEntity<PaymentResponse> payInvoice(
      HttpServletRequest httpRequest,
      @PathVariable UUID id,
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @Valid @RequestBody(required = false) PayRequest payRequest) {
    UUID callerCustomerId = getCallerCustomerId(httpRequest);
    PayOutcome outcome = paymentService.payInvoice(id, idempotencyKey, payRequest, callerCustomerId);
    return ResponseEntity.status(outcome.status()).body(outcome.response());
  }
}