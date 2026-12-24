package com.rithish.billing.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HmacSignerTest {

  private final HmacSigner signer = new HmacSigner();

  @Test
  void shouldSignPayloadWithHmacSha256() {
    String payload = "{\"invoiceId\":\"abc-123\",\"amountCents\":1000}";
    String secret = "my-webhook-secret";

    String signature = signer.sign(payload, secret);

    assertThat(signature).isNotBlank();
    assertThat(signature).hasSize(44); // Base64 of 32-byte SHA-256 HMAC
  }

  @Test
  void shouldProduceSameSignatureForSameInput() {
    String payload = "test-payload";
    String secret = "secret";

    String sig1 = signer.sign(payload, secret);
    String sig2 = signer.sign(payload, secret);

    assertThat(sig1).isEqualTo(sig2);
  }

  @Test
  void shouldProduceDifferentSignatureForDifferentSecret() {
    String payload = "test-payload";

    String sig1 = signer.sign(payload, "secret-a");
    String sig2 = signer.sign(payload, "secret-b");

    assertThat(sig1).isNotEqualTo(sig2);
  }
}
