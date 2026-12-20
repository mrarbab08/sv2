package com.simplify.service.security;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthRateLimiterTest {

    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-20T10:00:00Z"));
    private final AuthRateLimiter limiter = new AuthRateLimiter(now::get);

    @Test
    void accountLocksAfterFiveFailedLogins() {
        for (int i = 0; i < AuthRateLimiter.LOGIN_ACCOUNT_MAX_FAILURES; i++) {
            limiter.recordFailure("login", "10.0.0.1", "user@example.com");
        }
        RateLimitExceededException ex = assertThrows(RateLimitExceededException.class,
                () -> limiter.checkAllowed("login", "10.0.0.1", "user@example.com"));
        assertEquals(15 * 60, ex.getRetryAfterSeconds());
    }

    @Test
    void caseAndWhitespaceDoNotBypassTheAccountBucket() {
        for (int i = 0; i < AuthRateLimiter.LOGIN_ACCOUNT_MAX_FAILURES; i++) {
            limiter.recordFailure("login", "10.0.0.1", "User@Example.com ");
        }
        assertThrows(RateLimitExceededException.class,
                () -> limiter.checkAllowed("login", "10.0.0.2", "user@example.com"));
    }

    @Test
    void successfulLoginClearsTheAccountBucket() {
        for (int i = 0; i < AuthRateLimiter.LOGIN_ACCOUNT_MAX_FAILURES - 1; i++) {
            limiter.recordFailure("login", "10.0.0.1", "user@example.com");
        }
        limiter.recordSuccess("login", "user@example.com");
        for (int i = 0; i < AuthRateLimiter.LOGIN_ACCOUNT_MAX_FAILURES - 1; i++) {
            limiter.recordFailure("login", "10.0.0.1", "user@example.com");
        }
        assertDoesNotThrow(() -> limiter.checkAllowed("login", "10.0.0.1", "user@example.com"));
    }

    @Test
    void lockoutBacksOffExponentially() {
        for (int i = 0; i < AuthRateLimiter.LOGIN_ACCOUNT_MAX_FAILURES; i++) {
            limiter.recordFailure("login", "10.0.0.1", "user@example.com");
        }
        now.updateAndGet(t -> t.plus(Duration.ofMinutes(16)));
        for (int i = 0; i < AuthRateLimiter.LOGIN_ACCOUNT_MAX_FAILURES; i++) {
            limiter.recordFailure("login", "10.0.0.1", "user@example.com");
        }
        RateLimitExceededException ex = assertThrows(RateLimitExceededException.class,
                () -> limiter.checkAllowed("login", "10.0.0.1", "user@example.com"));
        assertEquals(30 * 60, ex.getRetryAfterSeconds());
    }

    @Test
    void forgotPasswordHasItsOwnBucketAndDoesNotLockLogin() {
        for (int i = 0; i < AuthRateLimiter.FORGOT_ACCOUNT_MAX_ATTEMPTS; i++) {
            limiter.recordFailure("forgot", "10.0.0.1", "user@example.com");
        }
        assertThrows(RateLimitExceededException.class,
                () -> limiter.checkAllowed("forgot", "10.0.0.1", "user@example.com"));
        assertDoesNotThrow(() -> limiter.checkAllowed("login", "10.0.0.1", "user@example.com"));
    }

    @Test
    void ipLocksAfterManyFailuresAcrossAccounts() {
        for (int i = 0; i < AuthRateLimiter.LOGIN_IP_MAX_FAILURES; i++) {
            limiter.recordFailure("login", "10.0.0.1", "user" + i + "@example.com");
        }
        assertThrows(RateLimitExceededException.class,
                () -> limiter.checkAllowed("login", "10.0.0.1", "someone-else@example.com"));
        assertDoesNotThrow(() -> limiter.checkAllowed("login", "10.0.0.2", "someone-else@example.com"));
    }

    @Test
    void windowExpiryAllowsRetry() {
        for (int i = 0; i < AuthRateLimiter.LOGIN_ACCOUNT_MAX_FAILURES; i++) {
            limiter.recordFailure("login", "10.0.0.1", "user@example.com");
        }
        now.updateAndGet(t -> t.plus(Duration.ofHours(25)));
        assertDoesNotThrow(() -> limiter.checkAllowed("login", "10.0.0.1", "user@example.com"));
    }

    @Test
    void retryAfterShrinksAsTimePasses() {
        for (int i = 0; i < AuthRateLimiter.LOGIN_ACCOUNT_MAX_FAILURES; i++) {
            limiter.recordFailure("login", "10.0.0.1", "user@example.com");
        }
        now.updateAndGet(t -> t.plus(Duration.ofMinutes(10)));
        RateLimitExceededException ex = assertThrows(RateLimitExceededException.class,
                () -> limiter.checkAllowed("login", "10.0.0.1", "user@example.com"));
        assertTrue(ex.getRetryAfterSeconds() <= 5 * 60);
    }

    @Test
    void trackedBucketsStayBounded() {
        for (int i = 0; i < AuthRateLimiter.MAX_ENTRIES + 500; i++) {
            limiter.recordFailure("login", "10.0.0.1", "user" + i + "@example.com");
        }
        assertTrue(limiter.entryCount() <= AuthRateLimiter.MAX_ENTRIES,
                "entry count was " + limiter.entryCount());
    }
}
