package com.flowsight.security;

import com.flowsight.exception.FlowsightException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

// Fixed-window rate limiter backed by Postgres, keyed by client + bucket.
// State is shared across app instances and survives restarts. The increment is
// a single atomic upsert; REQUIRES_NEW keeps the count from rolling back with
// a caller's failed transaction (a failed register attempt must still count).
@Component
@RequiredArgsConstructor
@Slf4j
// On the class, not on check(): the named methods call check() directly, which skips the proxy, so an
// annotation there left the count in the caller's transaction and a failed login rolled it back.
@Transactional(propagation = Propagation.REQUIRES_NEW)
public class RateLimiter {

    private static final String UPSERT = """
        INSERT INTO rate_limit_windows (bucket_key, window_start, count)
        VALUES (?, ?, 1)
        ON CONFLICT (bucket_key, window_start)
        DO UPDATE SET count = rate_limit_windows.count + 1
        RETURNING count
        """;

    private final JdbcTemplate jdbcTemplate;

    // login/register: 20/min/IP. Mobile carriers and offices put many people behind one address,
    // so guessing at a single account is limited separately below.
    public void checkAuthAttempt(String clientId) {
        check("auth:" + clientId, 20, Duration.ofMinutes(1));
    }

    // login: 10/15 min per account, whatever the address. Hashed so no email is stored.
    public void checkLoginForAccount(String email) {
        check("login:" + UUID.nameUUIDFromBytes(email.getBytes(StandardCharsets.UTF_8)), 10, Duration.ofMinutes(15));
    }

    // refresh/logout: 60/min/IP. They need a 256-bit token, so there is nothing to guess.
    public void checkSessionCall(String clientId) {
        check("session:" + clientId, 60, Duration.ofMinutes(1));
    }

    // account deletion asks for the password: 5/hour/user
    public void checkAccountDeletion(UUID userId) {
        check("account-delete:" + userId, 5, Duration.ofHours(1));
    }

    // uploads: 30/hour/user
    public void checkUploadAttempt(String clientId) {
        check("upload:" + clientId, 30, Duration.ofHours(1));
    }

    // reset requests: 5/hour/IP
    public void checkPasswordResetRequest(String clientId) {
        check("pwreset-req:" + clientId, 5, Duration.ofHours(1));
    }

    // reset confirms: 10/hour/IP, slows token brute force
    public void checkPasswordResetConfirm(String clientId) {
        check("pwreset-confirm:" + clientId, 10, Duration.ofHours(1));
    }

    public void check(String key, int capacity, Duration window) {
        long windowMillis = window.toMillis();
        long start = (Instant.now().toEpochMilli() / windowMillis) * windowMillis;
        Integer count;
        try {
            count = jdbcTemplate.queryForObject(
                UPSERT, Integer.class, truncateKey(key), Timestamp.from(Instant.ofEpochMilli(start)));
        } catch (Exception e) {
            // fail open on storage trouble: an outage must not lock everyone out
            log.error("Rate limiter storage failure for key {}: {}", key, e.getMessage());
            return;
        }
        if (count != null && count > capacity) {
            log.warn("Rate limit exceeded for key {}", key);
            throw new FlowsightException(
                "Too many requests. Please slow down and try again in a moment.",
                HttpStatus.TOO_MANY_REQUESTS
            );
        }
    }

    // Purge windows older than a day (longest window is 1 hour).
    @Scheduled(fixedDelayString = "PT1H")
    public void purgeExpired() {
        int deleted = jdbcTemplate.update(
            "DELETE FROM rate_limit_windows WHERE window_start < ?",
            Timestamp.from(Instant.now().minus(Duration.ofDays(1))));
        if (deleted > 0) log.debug("Purged {} stale rate-limit windows", deleted);
    }

    // bucket_key column is VARCHAR(160); keys are "prefix:ip-or-uuid" and normally
    // short, but never let a hostile oversized header break the insert
    private static String truncateKey(String key) {
        return key.length() <= 160 ? key : key.substring(0, 160);
    }
}
