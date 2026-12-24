package com.rithish.billing.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@Profile("local")
public class LocalDevSwaggerConfig implements WebMvcConfigurer {

  @Bean
  public WebMvcConfigurer swaggerPermitConfig() {
    return new WebMvcConfigurer() {};
  }
}
