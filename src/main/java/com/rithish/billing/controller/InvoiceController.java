package com.rithish.billing.controller;

import com.rithish.billing.dto.InvoiceResponse;
import com.rithish.billing.entity.Invoice.Status;
import com.rithish.billing.service.InvoiceService;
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

  @GetMapping("/{id}/invoices")
  public ResponseEntity<List<InvoiceResponse>> getInvoices(
      @PathVariable UUID id,
      @RequestParam(required = false) Status status) {
    if (status == null) {
      status = Status.OPEN;
    }
    List<InvoiceResponse> invoices = invoiceService.getInvoicesByCustomerAndStatus(id, status);
    return ResponseEntity.ok(invoices);
  }
}
