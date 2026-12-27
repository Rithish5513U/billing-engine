package com.rithish.billing.service;

import com.rithish.billing.dto.CustomerRequest;
import com.rithish.billing.dto.CustomerResponse;
import com.rithish.billing.entity.Customer;
import com.rithish.billing.exception.ApiException;
import com.rithish.billing.repository.CustomerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

  @Mock
  private CustomerRepository customerRepository;

  @InjectMocks
  private CustomerService customerService;

  private UUID customerId;
  private CustomerRequest request;

  @BeforeEach
  void setUp() {
    customerId = UUID.randomUUID();
    request = new CustomerRequest("alice@example.com", "Alice Smith", null, null);
  }

  @Test
  void shouldCreateCustomerAndReturnRawApiKey() {
    Customer saved = new Customer();
    saved.setId(customerId);
    saved.setEmail("alice@example.com");
    saved.setName("Alice Smith");
    saved.setApiKeyHash("some-hash");
    saved.setCreatedAt(LocalDateTime.now());

    lenient().when(customerRepository.existsByEmail("alice@example.com")).thenReturn(false);
    lenient().when(customerRepository.save(any(Customer.class))).thenReturn(saved);

    CustomerResponse response = customerService.createCustomer(request);

    assertThat(response.id()).isEqualTo(customerId);
    assertThat(response.email()).isEqualTo("alice@example.com");
    assertThat(response.name()).isEqualTo("Alice Smith");
    assertThat(response.apiKey()).isNotBlank();
    assertThat(response.apiKey()).startsWith("sk_live_");
    assertThat(response.createdAt()).isNotNull();
    verify(customerRepository).save(any(Customer.class));
  }

  @Test
  void shouldStoreOnlyApiKeyHashNotRawKey() {
    Customer saved = new Customer();
    saved.setId(customerId);
    saved.setEmail("alice@example.com");
    saved.setName("Alice Smith");
    saved.setApiKeyHash("stored-hash");
    saved.setCreatedAt(LocalDateTime.now());

    lenient().when(customerRepository.existsByEmail("alice@example.com")).thenReturn(false);
    lenient().when(customerRepository.save(any(Customer.class))).thenAnswer(invocation -> {
      Customer c = invocation.getArgument(0);
      // Verify the stored hash is not the raw key
      assertThat(c.getApiKeyHash()).isNotEqualTo("sk_live_");
      assertThat(c.getApiKeyHash()).hasSize(44); // Base64 of 32-byte SHA-256
      return c;
    });

    customerService.createCustomer(request);
  }

  @Test
  void shouldThrowConflictWhenEmailAlreadyExists() {
    lenient().when(customerRepository.existsByEmail("alice@example.com")).thenReturn(true);

    assertThatThrownBy(() -> customerService.createCustomer(request))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("CONFLICT"));
  }

  @Test
  void shouldGetCustomerWithoutRawApiKey() {
    Customer saved = new Customer();
    saved.setId(customerId);
    saved.setEmail("alice@example.com");
    saved.setName("Alice Smith");
    saved.setApiKeyHash("some-hash");
    saved.setCreatedAt(LocalDateTime.now());

    lenient().when(customerRepository.findById(customerId)).thenReturn(Optional.of(saved));

    CustomerResponse response = customerService.getCustomer(customerId);

    assertThat(response.id()).isEqualTo(customerId);
    assertThat(response.email()).isEqualTo("alice@example.com");
    assertThat(response.apiKey()).isNull(); // Raw key never returned again
  }

  @Test
  void shouldThrowNotFoundWhenCustomerDoesNotExist() {
    lenient().when(customerRepository.findById(customerId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> customerService.getCustomer(customerId))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("NOT_FOUND"));
  }

  @Test
  void shouldCreateCustomerWithWebhookFields() {
    CustomerRequest requestWithWebhook = new CustomerRequest(
        "bob@example.com", "Bob Smith", "https://bob.example.com/webhook", "whsec_bob");

    Customer saved = new Customer();
    saved.setId(customerId);
    saved.setEmail("bob@example.com");
    saved.setName("Bob Smith");
    saved.setApiKeyHash("some-hash");
    saved.setCreatedAt(LocalDateTime.now());

    lenient().when(customerRepository.existsByEmail("bob@example.com")).thenReturn(false);
    lenient().when(customerRepository.save(any(Customer.class))).thenAnswer(invocation -> {
      Customer c = invocation.getArgument(0);
      assertThat(c.getWebhookUrl()).isEqualTo("https://bob.example.com/webhook");
      assertThat(c.getWebhookSecret()).isEqualTo("whsec_bob");
      return c;
    });

    customerService.createCustomer(requestWithWebhook);
  }

  @Test
  void shouldGetCustomerByCallerId() {
    Customer saved = new Customer();
    saved.setId(customerId);
    saved.setEmail("alice@example.com");
    saved.setName("Alice Smith");
    saved.setApiKeyHash("some-hash");
    saved.setCreatedAt(LocalDateTime.now());

    lenient().when(customerRepository.findById(customerId)).thenReturn(Optional.of(saved));

    CustomerResponse response = customerService.getCustomerByCallerId(customerId);

    assertThat(response.id()).isEqualTo(customerId);
    assertThat(response.email()).isEqualTo("alice@example.com");
    assertThat(response.name()).isEqualTo("Alice Smith");
    assertThat(response.apiKey()).isNull(); // Raw key never returned again
  }

  @Test
  void shouldThrowUnauthorizedWhenCallerIdIsNull() {
    assertThatThrownBy(() -> customerService.getCustomerByCallerId(null))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("UNAUTHORIZED"));
  }

  @Test
  void shouldThrowNotFoundWhenCallerIdCustomerDoesNotExist() {
    UUID nonExistentId = UUID.randomUUID();
    lenient().when(customerRepository.findById(nonExistentId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> customerService.getCustomerByCallerId(nonExistentId))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("NOT_FOUND"));
  }
}