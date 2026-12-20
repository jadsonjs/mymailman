package com.mymailman.security;

import com.mymailman.config.MailmanProperties;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import static org.assertj.core.api.Assertions.assertThat;

class DeliveryProofTest {

    private DeliveryProof proof() {
        return new DeliveryProof(new MailmanProperties("q", "a".repeat(40), "", "s".repeat(40),
                Duration.ZERO, 50000, "[]", "http://localhost", "oauth", 10485760));
    }

    @Test
    void acceptsAuthenticProof() { assertThat(proof().verify(proof().create())).isTrue(); }


    @Test void rejectsModifiedProof() {
        String token = proof().create();
        assertThat(proof().verify(token + "x")).isFalse();
    }

    @Test
    void rejectsMalformedProof() { assertThat(proof().verify("not-a-proof")).isFalse(); }
}
