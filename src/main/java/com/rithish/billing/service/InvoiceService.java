package com.rithish.billing.service;

import com.rithish.billing.entity.Invoice;
import com.rithish.billing.dto.InvoiceResponse;
import com.rithish.billing.entity.Invoice.Status;
import com.rithish.billing.repository.InvoiceRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InvoiceService {

  private final InvoiceRepository invoiceRepository;

  public List<InvoiceResponse> getInvoicesByCustomerAndStatus(UUID customerId, Status status) {
    UUID apiKeyCustomerId = getCustomerIdFromRequest();
    if (apiKeyCustomerId != null && !apiKeyCustomerId.equals(customerId)) {
      throw new com.rithish.billing.exception.ApiException("FORBIDDEN", "customer does not own these invoices");
    }
    List<Invoice> invoices = invoiceRepository.findByCustomerIdAndStatus(customerId, status);
    return invoices.stream().map(this::toResponse).toList();
  }

  private UUID getCustomerIdFromRequest() {
    var attrs = RequestContextHolder.currentRequestAttributes();
    if (attrs == null) {
      return null;
    }
    Object customerId = attrs.getAttribute("billing.customerId", 0);
    if (customerId instanceof UUID) {
      return (UUID) customerId;
    }
    if (customerId instanceof String) {
      try {
        return UUID.fromString((String) customerId);
      } catch (IllegalArgumentException e) {
        return null;
      }
    }
    return null;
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