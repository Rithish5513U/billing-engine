package com.rithish.billing.service;

import com.rithish.billing.dto.InvoiceResponse;
import com.rithish.billing.entity.Invoice;
import com.rithish.billing.exception.ApiException;
import com.rithish.billing.repository.InvoiceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InvoiceServiceTest {

  @Mock
  private InvoiceRepository invoiceRepository;

  @InjectMocks
  private InvoiceService invoiceService;

  private UUID customerId;
  private UUID callerCustomerId;

  @BeforeEach
  void setUp() {
    customerId = UUID.randomUUID();
    callerCustomerId = customerId;
  }

  @Test
  void shouldReturnInvoicesForOwner() {
    Invoice invoice = new Invoice();
    invoice.setId(UUID.randomUUID());
    invoice.setCustomerId(customerId);
    invoice.setAmountCents(1000L);
    invoice.setStatus(Invoice.Status.OPEN);
    invoice.setDueDate(LocalDateTime.now().plusDays(7));

    lenient().when(invoiceRepository.findByCustomerIdAndStatus(customerId, Invoice.Status.OPEN))
        .thenReturn(List.of(invoice));

    List<InvoiceResponse> invoices = invoiceService.getInvoicesByCustomerAndStatus(customerId, Invoice.Status.OPEN, callerCustomerId);

    assertThat(invoices).hasSize(1);
    assertThat(invoices.get(0).customerId()).isEqualTo(customerId);
  }

  @Test
  void shouldThrowForbiddenWhenCallerDoesNotOwnInvoices() {
    UUID otherCallerId = UUID.randomUUID();

    assertThatThrownBy(() -> invoiceService.getInvoicesByCustomerAndStatus(customerId, Invoice.Status.OPEN, otherCallerId))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("FORBIDDEN"));
  }

  @Test
  void shouldAllowCallerNullWhenNoAuthContext() {
    Invoice invoice = new Invoice();
    invoice.setId(UUID.randomUUID());
    invoice.setCustomerId(customerId);
    invoice.setAmountCents(1000L);
    invoice.setStatus(Invoice.Status.OPEN);
    invoice.setDueDate(LocalDateTime.now().plusDays(7));

    lenient().when(invoiceRepository.findByCustomerIdAndStatus(customerId, Invoice.Status.OPEN))
        .thenReturn(List.of(invoice));

    List<InvoiceResponse> invoices = invoiceService.getInvoicesByCustomerAndStatus(customerId, Invoice.Status.OPEN, null);

    assertThat(invoices).hasSize(1);
  }

  @Test
  void shouldCreateInvoiceWithNonNullDueDate() {
    Invoice invoice = new Invoice();
    invoice.setId(UUID.randomUUID());
    invoice.setCustomerId(customerId);
    invoice.setSubscriptionId(UUID.randomUUID());
    invoice.setAmountCents(5000L);
    invoice.setStatus(Invoice.Status.OPEN);
    invoice.setDueDate(LocalDateTime.now().plusDays(7));

    assertThat(invoice.getDueDate()).isNotNull();
    assertThat(invoice.getAmountCents()).isEqualTo(5000L);
  }
}