package com.sualanchonete.api.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * In-memory rate limiter for the login endpoint.
 *
 * <p>Tracks failed attempts per identifier (username). After
 * {@code maxAttempts} consecutive failures within {@code windowSeconds}, the
 * identifier is blocked for {@code blockSeconds}.
 *
 * <p>A background thread cleans up stale entries every 5 minutes to prevent
 * unbounded memory growth.
 */
@Component
public class LoginRateLimiter {

    private final int maxAttempts;
    private final long windowSeconds;
    private final long blockSeconds;

    private static final class Bucket {
        final AtomicInteger count;
        final Instant windowStart;
        volatile Instant blockedUntil;

        Bucket(AtomicInteger count, Instant windowStart, Instant blockedUntil) {
            this.count = count;
            this.windowStart = windowStart;
            this.blockedUntil = blockedUntil;
        }
    }

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final ScheduledExecutorService cleaner = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "rate-limiter-cleaner");
        t.setDaemon(true);
        return t;
    });

    public LoginRateLimiter(
            @Value("${app.security.login-max-attempts:5}") int maxAttempts,
            @Value("${app.security.login-window-seconds:60}") long windowSeconds,
            @Value("${app.security.login-block-seconds:300}") long blockSeconds) {
        this.maxAttempts = maxAttempts;
        this.windowSeconds = windowSeconds;
        this.blockSeconds = blockSeconds;
        cleaner.scheduleAtFixedRate(this::cleanup, 5, 5, TimeUnit.MINUTES);
    }

    /** Returns true if the identifier is currently blocked. */
    public boolean isBlocked(String identifier) {
        Bucket b = buckets.get(identifier);
        return b != null && b.blockedUntil != null && Instant.now().isBefore(b.blockedUntil);
    }

    /** Records a failed attempt. Blocks the identifier if max attempts are reached. */
    public void recordFailure(String identifier) {
        Instant now = Instant.now();
        buckets.compute(identifier, (key, existing) -> {
            if (existing == null || now.isAfter(existing.windowStart.plusSeconds(windowSeconds))) {
                return new Bucket(new AtomicInteger(1), now, null);
            }
            int attempts = existing.count.incrementAndGet();
            if (attempts >= maxAttempts) {
                return new Bucket(existing.count, existing.windowStart, now.plusSeconds(blockSeconds));
            }
            return existing;
        });
    }

    /** Clears the record after a successful login. */
    public void recordSuccess(String identifier) {
        buckets.remove(identifier);
    }

    /** Returns how many seconds remain in the block, or 0 if not blocked. */
    public long secondsUntilUnblocked(String identifier) {
        Bucket b = buckets.get(identifier);
        if (b == null || b.blockedUntil == null) return 0;
        long remaining = b.blockedUntil.getEpochSecond() - Instant.now().getEpochSecond();
        return Math.max(0, remaining);
    }

    private void cleanup() {
        Instant now = Instant.now();
        buckets.entrySet().removeIf(e -> {
            Bucket b = e.getValue();
            boolean blockExpired = b.blockedUntil == null || now.isAfter(b.blockedUntil);
            boolean windowExpired = now.isAfter(b.windowStart.plusSeconds(windowSeconds));
            return blockExpired && windowExpired;
        });
    }
}
