package com.simulathon.security;

import com.simulathon.config.QuizProperties;
import com.simulathon.exception.RateLimitExceededException;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Component;

/**
 * Bounded in-memory per-attempt sliding-window rate limiter protecting examination
 * security-event ingestion against burst flooding or automated spam.
 */
@Component
public class ExamEventRateLimiter {

    private static final int MAX_TRACKED_ATTEMPTS = 10_000;
    private static final long WINDOW_SECONDS = 60L;

    private final QuizProperties quizProperties;
    private final Clock utcClock;
    private final ConcurrentHashMap<UUID, EventWindow> attemptWindows = new ConcurrentHashMap<>();

    public ExamEventRateLimiter(QuizProperties quizProperties, Clock utcClock) {
        this.quizProperties = quizProperties;
        this.utcClock = utcClock;
    }

    public void checkAndRecordAllowed(UUID attemptId) {
        if (attemptId == null || !quizProperties.getSecuritySettings().isRateLimitEnabled()) {
            return;
        }

        int maxPerMinute = quizProperties.getSecuritySettings().getMaxEventsPerMinutePerAttempt();
        Instant now = Instant.now(utcClock);
        evictExpiredIfNeeded(now);

        AtomicReference<Long> retryAfterRef = new AtomicReference<>();
        attemptWindows.compute(attemptId, (id, existing) -> {
            if (existing == null || isExpired(existing, now)) {
                return new EventWindow(now, 1);
            }
            if (existing.count() >= maxPerMinute) {
                long elapsed = now.getEpochSecond() - existing.windowStart().getEpochSecond();
                long retryAfter = Math.max(1L, WINDOW_SECONDS - elapsed);
                retryAfterRef.set(retryAfter);
                return existing;
            }
            return new EventWindow(existing.windowStart(), existing.count() + 1);
        });

        Long retryAfter = retryAfterRef.get();
        if (retryAfter != null) {
            throw new RateLimitExceededException(
                "Too many examination security events recorded in a short window. Please continue calmly.",
                retryAfter
            );
        }
    }

    private void evictExpiredIfNeeded(Instant now) {
        if (attemptWindows.size() < MAX_TRACKED_ATTEMPTS) {
            return;
        }
        attemptWindows.entrySet().removeIf(entry -> isExpired(entry.getValue(), now));
        if (attemptWindows.size() >= MAX_TRACKED_ATTEMPTS) {
            attemptWindows.entrySet().stream()
                .min(Comparator.comparing(e -> e.getValue().windowStart()))
                .map(Map.Entry::getKey)
                .ifPresent(attemptWindows::remove);
        }
    }

    private boolean isExpired(EventWindow window, Instant now) {
        return !window.windowStart().plusSeconds(WINDOW_SECONDS).isAfter(now);
    }

    private record EventWindow(Instant windowStart, int count) {
    }
}
