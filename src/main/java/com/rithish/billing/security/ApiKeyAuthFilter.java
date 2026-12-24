package com.rithish.billing.security;

import com.rithish.billing.repository.CustomerRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.UUID;

@Component
public class ApiKeyAuthFilter extends OncePerRequestFilter {

  private final CustomerRepository customerRepository;

  public ApiKeyAuthFilter(CustomerRepository customerRepository) {
    this.customerRepository = customerRepository;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {

    String path = request.getRequestURI();
    String method = request.getMethod();

    boolean isBillingRoute = path.startsWith("/api/v1/subscriptions") ||
        path.startsWith("/api/v1/invoices") ||
        path.startsWith("/api/v1/customers/");

    if (!isBillingRoute) {
      chain.doFilter(request, response);
      return;
    }

    String apiKey = request.getHeader("X-API-Key");
    if (apiKey == null || apiKey.isBlank()) {
      response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
      response.setContentType("application/json");
      response.getWriter().write("{\"code\":\"UNAUTHORIZED\",\"message\":\"missing X-API-Key header\",\"timestamp\":\"" + java.time.Instant.now() + "\"}");
      return;
    }

    String keyHash = sha256(apiKey);
    var customer = customerRepository.findByApiKeyHash(keyHash);
    if (customer.isEmpty()) {
      response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
      response.setContentType("application/json");
      response.getWriter().write("{\"code\":\"UNAUTHORIZED\",\"message\":\"invalid X-API-Key\",\"timestamp\":\"" + java.time.Instant.now() + "\"}");
      return;
    }

    UUID customerId = customer.get().getId();
    request.setAttribute("billing.customerId", customerId);

    // Tenant ownership: verify the customer ID in the path matches the API key's customer
    String pathCustomerId = extractPathCustomerId(path);
    if (pathCustomerId != null && !pathCustomerId.equals(customerId.toString())) {
      response.setStatus(HttpServletResponse.SC_FORBIDDEN);
      response.setContentType("application/json");
      response.getWriter().write("{\"code\":\"FORBIDDEN\",\"message\":\"customer does not own this resource\",\"timestamp\":\"" + java.time.Instant.now() + "\"}");
      return;
    }

    chain.doFilter(request, response);
  }

  private String extractPathCustomerId(String path) {
    if (path.startsWith("/api/v1/customers/")) {
      String remainder = path.substring("/api/v1/customers/".length());
      int slash = remainder.indexOf('/');
      String idPart = slash < 0 ? remainder : remainder.substring(0, slash);
      try {
        UUID.fromString(idPart);
        return idPart;
      } catch (IllegalArgumentException e) {
        return null;
      }
    }
    return null;
  }

  private String sha256(String input) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
      return Base64.getEncoder().encodeToString(hash);
    } catch (NoSuchAlgorithmException e) {
      throw new RuntimeException("SHA-256 unavailable", e);
    }
  }
}