package com.mymailman.security;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ProofRateLimiterTest {


    @Test
    void limitsOneClientAndAllowsAnotherClient() {
        var limiter = new ProofRateLimiter();
        for (int attempt = 0; attempt < 20; attempt++) assertThat(limiter.allow("192.0.2.1")).isTrue();
        assertThat(limiter.allow("192.0.2.1")).isFalse();
        assertThat(limiter.allow("192.0.2.2")).isTrue();
    }
}
