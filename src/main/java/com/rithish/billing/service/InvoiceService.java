package com.rithish.billing.service;

import com.rithish.billing.entity.Invoice;
import com.rithish.billing.dto.InvoiceResponse;
import com.rithish.billing.entity.Invoice.Status;
import com.rithish.billing.repository.InvoiceRepository;
import com.rithish.billing.exception.ApiException;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InvoiceService {

  private final InvoiceRepository invoiceRepository;

  public List<InvoiceResponse> getInvoicesByCustomerAndStatus(UUID customerId, Status status, UUID callerCustomerId) {
    if (callerCustomerId != null && !callerCustomerId.equals(customerId)) {
      throw new ApiException("FORBIDDEN", "customer does not own these invoices");
    }
    List<Invoice> invoices = invoiceRepository.findByCustomerIdAndStatus(customerId, status);
    return invoices.stream().map(this::toResponse).toList();
  }

  private InvoiceResponse toResponse(Invoice invoice) {
    return new InvoiceResponse(
        invoice.getId(),
        invoice.getSubscriptionId(),
        invoice.getCustomerId(),
        invoice.getAmountCents(),
        invoice.getStatus(),
        invoice.getDueDate(),
        invoice.getVersion());
  }
}