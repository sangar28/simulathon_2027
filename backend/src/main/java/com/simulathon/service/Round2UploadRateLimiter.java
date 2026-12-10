package com.simulathon.service;

import com.simulathon.config.Round2Properties;
import com.simulathon.exception.RateLimitExceededException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Bounded per-team sliding-window rate limiter for Round 2 upload initiation requests.
 *
 * <p>Operational limitation: rate-limit state is instance-local in memory; it resets on
 * process restart and is not shared across multiple horizontal backend replicas
 * (consistent with {@link LoginRateLimitService}).
 */
@Service
public class Round2UploadRateLimiter {

    private static final int MAX_TRACKED_TEAMS = 5000;
    private static final long WINDOW_SECONDS = 60L;

    private final Round2Properties round2Properties;
    private final Clock utcClock;
    private final ConcurrentHashMap<UUID, Deque<Instant>> requestTimestampsByTeam = new ConcurrentHashMap<>();

    public Round2UploadRateLimiter(Round2Properties round2Properties, Clock utcClock) {
        this.round2Properties = round2Properties;
        this.utcClock = utcClock;
    }

    public void checkUploadInitiationAllowed(UUID teamId) {
        if (teamId == null) {
            return;
        }
        if (requestTimestampsByTeam.size() > MAX_TRACKED_TEAMS) {
            requestTimestampsByTeam.clear();
        }
        Instant now = Instant.now(utcClock);
        Instant cutoff = now.minusSeconds(WINDOW_SECONDS);
        int limit = round2Properties.getMaxUploadInitiationsPerMinute();

        Deque<Instant> timestamps = requestTimestampsByTeam.computeIfAbsent(teamId, ignored -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= limit) {
                Instant oldest = timestamps.peekFirst();
                long retryAfter = oldest != null
                    ? Math.max(1L, WINDOW_SECONDS - java.time.Duration.between(oldest, now).getSeconds())
                    : WINDOW_SECONDS;
                throw new RateLimitExceededException(
                    "Too many file upload requests for your team. Please wait a moment before retrying.",
                    retryAfter
                );
            }
            timestamps.addLast(now);
        }
    }
}
