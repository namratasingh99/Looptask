package com.looptask.security;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Simple thread-safe in-memory fixed-window rate limiter suitable for single-node launches.
 */
@Component
public class InMemoryRateLimiter {

    private static final int EVICTION_THRESHOLD = 2000;

    private final Clock clock;
    private final Map<String, WindowCounter> counters = new ConcurrentHashMap<>();
    private final AtomicInteger checks = new AtomicInteger(0);

    public InMemoryRateLimiter() {
        this(Clock.systemUTC());
    }

    public InMemoryRateLimiter(Clock clock) {
        this.clock = clock;
    }

    public RateLimitResult tryConsume(String key, int maxRequests, long windowSeconds) {
        Instant now = clock.instant();
        if (checks.incrementAndGet() % 200 == 0 || counters.size() > EVICTION_THRESHOLD) {
            evictExpired(now);
        }

        WindowCounter counter = counters.compute(key, (k, existing) -> {
            if (existing == null || !existing.windowExpiresAt.isAfter(now)) {
                return new WindowCounter(1, now.plusSeconds(windowSeconds));
            }
            existing.count += 1;
            return existing;
        });

        if (counter.count <= maxRequests) {
            return new RateLimitResult(true, 0);
        }
        long retryAfter = Math.max(1L, counter.windowExpiresAt.getEpochSecond() - now.getEpochSecond());
        return new RateLimitResult(false, retryAfter);
    }

    private void evictExpired(Instant now) {
        counters.entrySet().removeIf(entry -> !entry.getValue().windowExpiresAt.isAfter(now));
    }

    private static final class WindowCounter {
        private int count;
        private final Instant windowExpiresAt;

        private WindowCounter(int count, Instant windowExpiresAt) {
            this.count = count;
            this.windowExpiresAt = windowExpiresAt;
        }
    }

    public record RateLimitResult(boolean allowed, long retryAfterSeconds) {
    }
}

