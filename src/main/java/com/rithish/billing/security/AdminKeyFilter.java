package com.rithish.billing.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class AdminKeyFilter extends OncePerRequestFilter {

  @Value("${billing.admin-key:}")
  private String adminKey;

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {

    String path = request.getRequestURI();
    String method = request.getMethod();

    boolean isAdminSetupRoute = ("POST".equals(method) && (path.equals("/api/v1/customers") || path.equals("/api/v1/plans")));

    if (isAdminSetupRoute) {
      String providedKey = request.getHeader("X-Admin-Key");
      if (adminKey == null || adminKey.isBlank() || !adminKey.equals(providedKey)) {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.getWriter().write("{\"code\":\"UNAUTHORIZED\",\"message\":\"missing or invalid X-Admin-Key\",\"timestamp\":\"" + java.time.Instant.now() + "\"}");
        return;
      }
    }

    filterChain.doFilter(request, response);
  }
}
