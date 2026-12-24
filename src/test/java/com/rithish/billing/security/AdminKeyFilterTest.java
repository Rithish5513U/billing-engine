package com.rithish.billing.security;

import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.PrintWriter;
import java.io.StringWriter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminKeyFilterTest {

  @Mock
  private HttpServletRequest request;

  @Mock
  private HttpServletResponse response;

  private AdminKeyFilter filter;

  @BeforeEach
  void setUp() throws Exception {
    filter = new AdminKeyFilter();
    var field = AdminKeyFilter.class.getDeclaredField("adminKey");
    field.setAccessible(true);
    field.set(filter, "test-admin-key-123");

    // Mock response.getWriter()
    var stringWriter = new StringWriter();
    var printWriter = new PrintWriter(stringWriter);
    lenient().when(response.getWriter()).thenReturn(printWriter);
  }

  @Test
  void shouldReturn401WhenAdminKeyMissingOnCreateCustomer() throws Exception {
    when(request.getRequestURI()).thenReturn("/api/v1/customers");
    when(request.getMethod()).thenReturn("POST");
    when(request.getHeader("X-Admin-Key")).thenReturn(null);

    filter.doFilterInternal(request, response, (req, res) -> {
      throw new RuntimeException("Filter chain should not be called");
    });

    verify(response).setStatus(401);
  }

  @Test
  void shouldReturn401WhenAdminKeyInvalidOnCreateCustomer() throws Exception {
    when(request.getRequestURI()).thenReturn("/api/v1/customers");
    when(request.getMethod()).thenReturn("POST");
    when(request.getHeader("X-Admin-Key")).thenReturn("wrong-key");

    filter.doFilterInternal(request, response, (req, res) -> {
      throw new RuntimeException("Filter chain should not be called");
    });

    verify(response).setStatus(401);
  }

  @Test
  void shouldPassThroughWhenAdminKeyValidOnCreateCustomer() throws Exception {
    when(request.getRequestURI()).thenReturn("/api/v1/customers");
    when(request.getMethod()).thenReturn("POST");
    when(request.getHeader("X-Admin-Key")).thenReturn("test-admin-key-123");

    boolean[] called = {false};
    filter.doFilterInternal(request, response, (req, res) -> {
      called[0] = true;
    });

    assertThat(called[0]).isTrue();
  }

  @Test
  void shouldPassThroughWhenAdminKeyValidOnCreatePlan() throws Exception {
    when(request.getRequestURI()).thenReturn("/api/v1/plans");
    when(request.getMethod()).thenReturn("POST");
    when(request.getHeader("X-Admin-Key")).thenReturn("test-admin-key-123");

    boolean[] called = {false};
    filter.doFilterInternal(request, response, (req, res) -> {
      called[0] = true;
    });

    assertThat(called[0]).isTrue();
  }

  @Test
  void shouldPassThroughForNonAdminRoutes() throws Exception {
    when(request.getRequestURI()).thenReturn("/api/v1/subscriptions");
    when(request.getMethod()).thenReturn("POST");

    boolean[] called = {false};
    filter.doFilterInternal(request, response, (req, res) -> {
      called[0] = true;
    });

    assertThat(called[0]).isTrue();
  }

  @Test
  void shouldPassThroughForGetPlans() throws Exception {
    when(request.getRequestURI()).thenReturn("/api/v1/plans");
    when(request.getMethod()).thenReturn("GET");

    boolean[] called = {false};
    filter.doFilterInternal(request, response, (req, res) -> {
      called[0] = true;
    });

    assertThat(called[0]).isTrue();
  }
}