package com.rithish.billing.controller;

import com.rithish.billing.dto.InvoiceResponse;
import com.rithish.billing.entity.Invoice.Status;
import com.rithish.billing.service.InvoiceService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/customers")
public class InvoiceController {

  private final InvoiceService invoiceService;

  public InvoiceController(InvoiceService invoiceService) {
    this.invoiceService = invoiceService;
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

  @GetMapping("/{id}/invoices")
  public ResponseEntity<List<InvoiceResponse>> getInvoices(
      HttpServletRequest request,
      @PathVariable UUID id,
      @RequestParam(required = false) Status status) {
    if (status == null) {
      status = Status.OPEN;
    }
    UUID callerCustomerId = getCallerCustomerId(request);
    List<InvoiceResponse> invoices = invoiceService.getInvoicesByCustomerAndStatus(id, status, callerCustomerId);
    return ResponseEntity.ok(invoices);
  }
}