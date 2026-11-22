package com.mark1.tax.security;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimiterTest {

    @Test
    void requestsOverTheLimitWaitUntilTheWindowEnds() {
        RateLimiter limiter = new RateLimiter();
        for (int i = 0; i < 3; i++) {
            assertThat(limiter.acquire("ip:1", 3, Duration.ofMinutes(1))).isZero();
        }
        Duration wait = limiter.acquire("ip:1", 3, Duration.ofMinutes(1));
        assertThat(wait).isPositive().isLessThanOrEqualTo(Duration.ofMinutes(1));
        assertThat(limiter.acquire("ip:2", 3, Duration.ofMinutes(1))).isZero();
    }
}
