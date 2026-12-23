package com.rithish.billing.controller;

import com.rithish.billing.dto.PaymentResponse;
import com.rithish.billing.dto.PayOutcome;
import com.rithish.billing.dto.PayRequest;
import com.rithish.billing.service.PaymentService;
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

  @PostMapping("/{id}/pay")
  public ResponseEntity<PaymentResponse> payInvoice(
      @PathVariable UUID id,
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @Valid @RequestBody(required = false) PayRequest request) {
    PayOutcome outcome = paymentService.payInvoice(id, idempotencyKey, request);
    return ResponseEntity.status(outcome.status()).body(outcome.response());
  }
}
