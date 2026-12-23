package com.rithish.billing.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;

@Configuration
public class OpenApiConfig {

  @Bean
  public OpenAPI billingOpenAPI() {
    return new OpenAPI()
        .info(new Info()
            .title("Mini Subscription & Billing Engine")
            .version("0.0.1")
            .description("Backend API for managing customers, plans, subscriptions, invoices, and payments")
            .license(new License().name("MIT").url("https://opensource.org/licenses/MIT")));
  }
}
