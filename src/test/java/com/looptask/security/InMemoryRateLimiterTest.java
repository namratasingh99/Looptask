package com.looptask.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryRateLimiterTest {

    @Test
    void shouldBlockRequestsAboveLimitAndResetAfterWindowExpires() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T10:00:00Z"));
        InMemoryRateLimiter limiter = new InMemoryRateLimiter(clock);

        assertThat(limiter.tryConsume("login:127.0.0.1", 2, 60).allowed()).isTrue();
        assertThat(limiter.tryConsume("login:127.0.0.1", 2, 60).allowed()).isTrue();

        InMemoryRateLimiter.RateLimitResult blocked = limiter.tryConsume("login:127.0.0.1", 2, 60);
        assertThat(blocked.allowed()).isFalse();
        assertThat(blocked.retryAfterSeconds()).isEqualTo(60);

        clock.advanceSeconds(61);
        assertThat(limiter.tryConsume("login:127.0.0.1", 2, 60).allowed()).isTrue();
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        private void advanceSeconds(long seconds) {
            this.current = this.current.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}

