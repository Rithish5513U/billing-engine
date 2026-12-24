package com.rithish.billing.security;

import com.rithish.billing.entity.Customer;
import com.rithish.billing.repository.CustomerRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApiKeyAuthFilterTest {

  @Mock
  private CustomerRepository customerRepository;

  @Mock
  private HttpServletRequest request;

  @Mock
  private HttpServletResponse response;

  private ApiKeyAuthFilter filter;
  private UUID customerId;
  private String validKeyHash;
  private String invalidKeyHash;

  @BeforeEach
  void setUp() throws Exception {
    customerId = UUID.randomUUID();
    validKeyHash = sha256("valid-key");
    invalidKeyHash = sha256("invalid-key");

    filter = new ApiKeyAuthFilter(customerRepository);

    Customer customer = new Customer();
    customer.setId(customerId);
    lenient().when(customerRepository.findByApiKeyHash(validKeyHash)).thenReturn(Optional.of(customer));
    lenient().when(customerRepository.findByApiKeyHash(invalidKeyHash)).thenReturn(Optional.empty());

    var stringWriter = new StringWriter();
    var printWriter = new PrintWriter(stringWriter);
    lenient().when(response.getWriter()).thenReturn(printWriter);
  }

  private static String sha256(String input) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
      return Base64.getEncoder().encodeToString(hash);
    } catch (NoSuchAlgorithmException e) {
      throw new RuntimeException(e);
    }
  }

  private void setRequest(String uri, String method, String apiKey) {
    lenient().when(request.getRequestURI()).thenReturn(uri);
    lenient().when(request.getMethod()).thenReturn(method);
    lenient().when(request.getHeader("X-API-Key")).thenReturn(apiKey);
  }

  @Test
  void shouldReturn401WhenApiKeyMissing() throws Exception {
    setRequest("/api/v1/subscriptions", "POST", null);

    filter.doFilterInternal(request, response, (req, res) -> {
      throw new RuntimeException("Filter chain should not be called");
    });

    verify(response).setStatus(401);
  }

  @Test
  void shouldReturn401WhenApiKeyInvalid() throws Exception {
    setRequest("/api/v1/subscriptions", "POST", "invalid-key");

    filter.doFilterInternal(request, response, (req, res) -> {
      throw new RuntimeException("Filter chain should not be called");
    });

    verify(response).setStatus(401);
  }

  @Test
  void shouldPassThroughForValidApiKeyOnSubscriptionCreate() throws Exception {
    setRequest("/api/v1/subscriptions", "POST", "valid-key");

    boolean[] called = {false};
    filter.doFilterInternal(request, response, (req, res) -> {
      called[0] = true;
    });

    assertThat(called[0]).isTrue();
  }

  @Test
  void shouldReturn403ForCrossCustomerAccess() throws Exception {
    UUID otherCustomerId = UUID.randomUUID();
    setRequest("/api/v1/customers/" + otherCustomerId + "/invoices", "GET", "valid-key");

    filter.doFilterInternal(request, response, (req, res) -> {
      throw new RuntimeException("Filter chain should not be called");
    });

    verify(response).setStatus(403);
  }

  @Test
  void shouldPassThroughForNonBillingRoutes() throws Exception {
    setRequest("/api/v1/plans", "GET", null);

    boolean[] called = {false};
    filter.doFilterInternal(request, response, (req, res) -> {
      called[0] = true;
    });

    assertThat(called[0]).isTrue();
  }
}