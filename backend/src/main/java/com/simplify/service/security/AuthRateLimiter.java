package com.simplify.service.security;

import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory throttling for the unauthenticated auth endpoints (login, forgot-password).
 * Tracks failures per client IP and per account, locks the key for a backoff period once
 * the limit is reached, and doubles the lockout for repeated lockouts. No external
 * infrastructure is required; a single-node deployment is the current architecture.
 */
@Service
public class AuthRateLimiter {

    public static final int LOGIN_ACCOUNT_MAX_FAILURES = 5;
    public static final int LOGIN_IP_MAX_FAILURES = 20;
    public static final int FORGOT_ACCOUNT_MAX_ATTEMPTS = 5;
    public static final int FORGOT_IP_MAX_ATTEMPTS = 20;

    static final Duration WINDOW = Duration.ofMinutes(15);
    static final Duration BASE_LOCKOUT = Duration.ofMinutes(15);
    static final Duration MAX_LOCKOUT = Duration.ofHours(24);
    /** Hard cap on tracked buckets so spoofed/rotating keys cannot grow the map without bound. */
    static final int MAX_ENTRIES = 10_000;

    private final Map<String, Attempts> attemptsByKey = new ConcurrentHashMap<>();
    private final BackoffClock clock;

    public AuthRateLimiter() {
        this(Instant::now);
    }

    /** Visible for tests: allows a deterministic clock. */
    AuthRateLimiter(BackoffClock clock) {
        this.clock = clock;
    }

    @FunctionalInterface
    interface BackoffClock {
        Instant now();
    }

    /** Throws when either the IP or the account is currently locked. */
    public void checkAllowed(String action, String clientIp, String account) {
        Instant now = clock.now();
        checkKey(key(action, "ip", clientIp), now);
        checkKey(key(action, "acct", normalizeAccount(account)), now);
    }

    /** Records a failed login or a forgot-password attempt and applies lockout when the limit is hit. */
    public void recordFailure(String action, String clientIp, String account) {
        record(key(action, "ip", clientIp), maxFor(action, true));
        record(key(action, "acct", normalizeAccount(account)), maxFor(action, false));
    }

    /** Clears the account's failure history after a successful login. The IP history is kept. */
    public void recordSuccess(String action, String account) {
        attemptsByKey.remove(key(action, "acct", normalizeAccount(account)));
    }

    private void checkKey(String key, Instant now) {
        Attempts attempts = attemptsByKey.get(key);
        if (attempts == null) {
            return;
        }
        Instant lockedUntil = attempts.lockedUntil();
        if (lockedUntil != null && lockedUntil.isAfter(now)) {
            long retryAfter = Math.max(1, Duration.between(now, lockedUntil).toSeconds());
            throw new RateLimitExceededException(
                    "Too many attempts. Try again in " + retryAfter + " seconds.", retryAfter);
        }
    }

    private void record(String key, int maxFailures) {
        Instant now = clock.now();
        attemptsByKey.compute(key, (k, existing) -> {
            if (existing == null || windowExpired(existing, now)) {
                return new Attempts(1, now, null, existing == null ? 0 : existing.lockoutCount());
            }
            int failures = existing.failures() + 1;
            if (failures >= maxFailures) {
                int lockoutCount = existing.lockoutCount() + 1;
                Duration lockout = lockoutFor(lockoutCount);
                return new Attempts(failures, existing.windowStart(), now.plus(lockout), lockoutCount);
            }
            return new Attempts(failures, existing.windowStart(), existing.lockedUntil(), existing.lockoutCount());
        });
        prune(now);
    }

    private static boolean windowExpired(Attempts attempts, Instant now) {
        if (attempts.lockedUntil() != null && attempts.lockedUntil().isAfter(now)) {
            return false;
        }
        return attempts.windowStart().plus(WINDOW).isBefore(now);
    }

    private static Duration lockoutFor(int lockoutCount) {
        long multiplier = 1L << Math.min(lockoutCount - 1, 10);
        Duration lockout = BASE_LOCKOUT.multipliedBy(multiplier);
        return lockout.compareTo(MAX_LOCKOUT) > 0 ? MAX_LOCKOUT : lockout;
    }

    private void prune(Instant now) {
        if (attemptsByKey.size() > 1000) {
            attemptsByKey.entrySet().removeIf(entry -> {
                Attempts attempts = entry.getValue();
                boolean locked = attempts.lockedUntil() != null && attempts.lockedUntil().isAfter(now);
                return !locked && attempts.windowStart().plus(MAX_LOCKOUT).isBefore(now);
            });
        }
        if (attemptsByKey.size() < MAX_ENTRIES) {
            return;
        }
        // Hard bound: evict the oldest unlocked buckets first, then the oldest locked ones.
        evictOldest(now, false, attemptsByKey.size() - MAX_ENTRIES + 1);
        if (attemptsByKey.size() >= MAX_ENTRIES) {
            evictOldest(now, true, attemptsByKey.size() - MAX_ENTRIES + 1);
        }
    }

    private void evictOldest(Instant now, boolean includeLocked, int count) {
        attemptsByKey.entrySet().stream()
                .filter(entry -> includeLocked
                        || entry.getValue().lockedUntil() == null
                        || !entry.getValue().lockedUntil().isAfter(now))
                .sorted(java.util.Comparator.comparing(entry -> entry.getValue().windowStart()))
                .limit(Math.max(0, count))
                .map(java.util.Map.Entry::getKey)
                .toList()
                .forEach(attemptsByKey::remove);
    }

    /** Visible for tests: number of tracked buckets. */
    int entryCount() {
        return attemptsByKey.size();
    }

    private static int maxFor(String action, boolean ip) {
        if ("forgot".equals(action)) {
            return ip ? FORGOT_IP_MAX_ATTEMPTS : FORGOT_ACCOUNT_MAX_ATTEMPTS;
        }
        return ip ? LOGIN_IP_MAX_FAILURES : LOGIN_ACCOUNT_MAX_FAILURES;
    }

    private static String key(String action, String kind, String value) {
        return action + ':' + kind + ':' + (value == null ? "" : value.trim().toLowerCase(Locale.ROOT));
    }

    private static String normalizeAccount(String account) {
        return account == null ? "" : account.trim().toLowerCase(Locale.ROOT);
    }

    private record Attempts(int failures, Instant windowStart, Instant lockedUntil, int lockoutCount) { }
}
