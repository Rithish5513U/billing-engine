package com.rithish.billing.config;

import com.rithish.billing.security.AdminKeyFilter;
import com.rithish.billing.security.ApiKeyAuthFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.config.http.SessionCreationPolicy;

@Configuration
public class SecurityConfig {

  private final AdminKeyFilter adminKeyFilter;
  private final ApiKeyAuthFilter apiKeyAuthFilter;

  public SecurityConfig(AdminKeyFilter adminKeyFilter, ApiKeyAuthFilter apiKeyAuthFilter) {
    this.adminKeyFilter = adminKeyFilter;
    this.apiKeyAuthFilter = apiKeyAuthFilter;
  }

  @Bean
  public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
    http
        .csrf(csrf -> csrf.disable())
        .sessionManagement(session -> session
            .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(auth -> auth
            .requestMatchers("/actuator/health").permitAll()
            .anyRequest().authenticated()
        )
        .addFilterBefore(adminKeyFilter, UsernamePasswordAuthenticationFilter.class)
        .addFilterBefore(apiKeyAuthFilter, AdminKeyFilter.class);

    return http.build();
  }
}