package com.rithish.billing.service;

import org.springframework.stereotype.Component;

@Component
public class PaymentGatewaySimulator {

  public PaymentResult simulate(String customerEmail, Long amountCents) throws InterruptedException {
    Thread.sleep(100);
    if (customerEmail.endsWith("@fail.test") || amountCents == 9999) {
      return PaymentResult.FAILED;
    }
    return PaymentResult.SUCCEEDED;
  }

  public enum PaymentResult {
    SUCCEEDED,
    FAILED
  }
}
