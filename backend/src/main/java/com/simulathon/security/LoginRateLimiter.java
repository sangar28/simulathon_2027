package com.simulathon.security;

import com.simulathon.config.LoginRateLimitProperties;
import com.simulathon.exception.RateLimitExceededException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Component;

/**
 * Lightweight, bounded, expiring in-memory rate limiter for failed login attempts.
 *
 * <p>Important limitation: state is stored in JVM memory for a single application instance and resets
 * on restart or redeploy. It does not share state across multiple distributed instances.
 */
@Component
public class LoginRateLimiter {

    private static final String RATE_LIMIT_MESSAGE =
        "Too many failed login attempts. Please try again later.";
    private static final String UNKNOWN_CLIENT_IP = "unknown";

    private final LoginRateLimitProperties properties;
    private final Clock utcClock;
    private final ConcurrentHashMap<String, AttemptWindow> buckets = new ConcurrentHashMap<>();

    public LoginRateLimiter(LoginRateLimitProperties properties, Clock utcClock) {
        this.properties = properties;
        this.utcClock = utcClock;
    }

    public void checkParticipantAllowed(String clientIp, String teamRegistrationId, String email) {
        if (!properties.isEnabled()) {
            return;
        }
        String ip = normalizeIp(clientIp);
        checkBucket(ipKey(ip), properties.getMaxIpFailures());
        checkBucket(participantAccountKey(ip, teamRegistrationId, email), properties.getMaxAccountFailures());
    }

    public void recordParticipantFailure(String clientIp, String teamRegistrationId, String email) {
        if (!properties.isEnabled()) {
            return;
        }
        String ip = normalizeIp(clientIp);
        incrementBucket(ipKey(ip));
        incrementBucket(participantAccountKey(ip, teamRegistrationId, email));
    }

    public void recordParticipantSuccess(String clientIp, String teamRegistrationId, String email) {
        if (!properties.isEnabled()) {
            return;
        }
        String ip = normalizeIp(clientIp);
        buckets.remove(participantAccountKey(ip, teamRegistrationId, email));
    }

    public void checkAdminAllowed(String clientIp, String username) {
        if (!properties.isEnabled()) {
            return;
        }
        String ip = normalizeIp(clientIp);
        checkBucket(ipKey(ip), properties.getMaxIpFailures());
        checkBucket(adminAccountKey(ip, username), properties.getMaxAccountFailures());
    }

    public void recordAdminFailure(String clientIp, String username) {
        if (!properties.isEnabled()) {
            return;
        }
        String ip = normalizeIp(clientIp);
        incrementBucket(ipKey(ip));
        incrementBucket(adminAccountKey(ip, username));
    }

    public void recordAdminSuccess(String clientIp, String username) {
        if (!properties.isEnabled()) {
            return;
        }
        String ip = normalizeIp(clientIp);
        buckets.remove(adminAccountKey(ip, username));
    }

    public String resolveClientIp(HttpServletRequest request) {
        if (request == null) {
            return UNKNOWN_CLIENT_IP;
        }
        if (properties.isTrustForwardedFor()) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                int commaIdx = forwarded.indexOf(',');
                String firstIp = commaIdx >= 0 ? forwarded.substring(0, commaIdx) : forwarded;
                String trimmed = firstIp.trim();
                if (!trimmed.isEmpty()) {
                    return trimmed;
                }
            }
        }
        String remoteAddr = request.getRemoteAddr();
        return (remoteAddr == null || remoteAddr.isBlank()) ? UNKNOWN_CLIENT_IP : remoteAddr.trim();
    }

    int getTrackedBucketCount() {
        return buckets.size();
    }

    private void checkBucket(String key, int maxFailures) {
        Instant now = Instant.now(utcClock);
        AtomicReference<Long> retryAfterRef = new AtomicReference<>();

        buckets.computeIfPresent(key, (k, existing) -> {
            if (isExpired(existing, now)) {
                return null;
            }
            if (existing.failures() >= maxFailures) {
                Instant resetAt = existing.windowStart().plusSeconds(properties.getWindowSeconds());
                long secondsRemaining = Math.max(1L, Duration.between(now, resetAt).getSeconds());
                retryAfterRef.set(secondsRemaining);
            }
            return existing;
        });

        Long retryAfter = retryAfterRef.get();
        if (retryAfter != null) {
            throw new RateLimitExceededException(RATE_LIMIT_MESSAGE, retryAfter);
        }
    }

    private void incrementBucket(String key) {
        Instant now = Instant.now(utcClock);
        ensureCapacity(key, now);

        buckets.compute(key, (k, existing) -> {
            if (existing == null || isExpired(existing, now)) {
                return new AttemptWindow(1, now, now);
            }
            return new AttemptWindow(existing.failures() + 1, existing.windowStart(), now);
        });
    }

    private void ensureCapacity(String incomingKey, Instant now) {
        if (buckets.containsKey(incomingKey) || buckets.size() < properties.getMaxEntries()) {
            return;
        }
        buckets.entrySet().removeIf(entry -> isExpired(entry.getValue(), now));
        while (buckets.size() >= properties.getMaxEntries()) {
            String oldestKey = buckets.entrySet().stream()
                .min(Comparator.comparing(e -> e.getValue().lastUpdated()))
                .map(Map.Entry::getKey)
                .orElse(null);
            if (oldestKey == null) {
                break;
            }
            buckets.remove(oldestKey);
        }
    }

    private boolean isExpired(AttemptWindow window, Instant now) {
        Instant expiresAt = window.windowStart().plusSeconds(properties.getWindowSeconds());
        return !now.isBefore(expiresAt);
    }

    private String ipKey(String ip) {
        return "ip:" + ip;
    }

    private String participantAccountKey(String ip, String teamRegistrationId, String email) {
        String normalizedTeam = teamRegistrationId == null ? "" : teamRegistrationId.trim().toUpperCase(Locale.ROOT);
        String normalizedEmail = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        return "acct:participant:" + ip + ":" + normalizedTeam + ":" + normalizedEmail;
    }

    private String adminAccountKey(String ip, String username) {
        String normalizedUser = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        return "acct:admin:" + ip + ":" + normalizedUser;
    }

    private String normalizeIp(String clientIp) {
        return (clientIp == null || clientIp.isBlank()) ? UNKNOWN_CLIENT_IP : clientIp.trim();
    }

    private record AttemptWindow(int failures, Instant windowStart, Instant lastUpdated) {
    }
}
