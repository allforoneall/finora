package com.mark1.tax.security;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Fixed-window counters kept in memory. Enough for one backend instance; several instances would need a shared store. */
@Component
public class RateLimiter {

    private static final int CLEANUP_THRESHOLD = 50_000;

    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    private record Window(Instant resetAt, int count) {
    }

    /** Counts one request and returns how long to wait, or {@link Duration#ZERO} if it is allowed. */
    public Duration acquire(String key, int limit, Duration period) {
        Instant now = Instant.now();
        if (windows.size() > CLEANUP_THRESHOLD) {
            windows.values().removeIf(window -> !window.resetAt().isAfter(now));
        }
        Window window = windows.compute(key, (k, current) -> current == null || !current.resetAt().isAfter(now)
                ? new Window(now.plus(period), 1)
                : new Window(current.resetAt(), current.count() + 1));
        return window.count() <= limit ? Duration.ZERO : Duration.between(now, window.resetAt());
    }
}
