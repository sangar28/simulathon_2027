package com.simulathon.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulathon.config.LoginRateLimitProperties;
import com.simulathon.exception.RateLimitExceededException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class LoginRateLimiterTest {

    @Test
    void allowsUpToMaxFailuresBlocksNextAndExpiresAfterWindow() {
        AtomicReference<Instant> nowRef = new AtomicReference<>(Instant.parse("2027-01-10T10:00:00Z"));
        Clock mutableClock = mutableClock(nowRef);

        LoginRateLimitProperties props = new LoginRateLimitProperties();
        props.setMaxAccountFailures(3);
        props.setMaxIpFailures(10);
        props.setWindowSeconds(60L);
        props.setMaxEntries(100);

        LoginRateLimiter limiter = new LoginRateLimiter(props, mutableClock);

        for (int i = 0; i < 3; i++) {
            limiter.checkParticipantAllowed("10.0.0.1", "TH27-SIM-0001", "user@kct.ac.in");
            limiter.recordParticipantFailure("10.0.0.1", "TH27-SIM-0001", "user@kct.ac.in");
        }

        assertThatThrownBy(() -> limiter.checkParticipantAllowed("10.0.0.1", "TH27-SIM-0001", "user@kct.ac.in"))
                .isInstanceOf(RateLimitExceededException.class)
                .satisfies(ex -> assertThat(((RateLimitExceededException) ex).getRetryAfterSeconds()).isGreaterThan(0));

        // Advance past 60s window
        nowRef.set(Instant.parse("2027-01-10T10:01:01Z"));
        assertThatNoException().isThrownBy(() ->
                limiter.checkParticipantAllowed("10.0.0.1", "TH27-SIM-0001", "user@kct.ac.in")
        );
    }

    @Test
    void keepsClientsIndependentAndResetsAccountBucketOnSuccess() {
        Clock fixedClock = Clock.fixed(Instant.parse("2027-01-10T10:00:00Z"), ZoneOffset.UTC);
        LoginRateLimitProperties props = new LoginRateLimitProperties();
        props.setMaxAccountFailures(2);
        props.setMaxIpFailures(10);
        props.setWindowSeconds(300L);

        LoginRateLimiter limiter = new LoginRateLimiter(props, fixedClock);

        limiter.recordAdminFailure("10.0.0.1", "event_admin");
        limiter.recordAdminFailure("10.0.0.1", "event_admin");

        assertThatThrownBy(() -> limiter.checkAdminAllowed("10.0.0.1", "event_admin"))
                .isInstanceOf(RateLimitExceededException.class);

        // Independent IP targeting the same account is not blocked
        assertThatNoException().isThrownBy(() -> limiter.checkAdminAllowed("10.0.0.2", "event_admin"));

        // Success clears the account bucket for client 10.0.0.2
        limiter.recordAdminFailure("10.0.0.2", "event_admin");
        limiter.recordAdminSuccess("10.0.0.2", "event_admin");
        limiter.recordAdminFailure("10.0.0.2", "event_admin");
        assertThatNoException().isThrownBy(() -> limiter.checkAdminAllowed("10.0.0.2", "event_admin"));
    }

    @Test
    void enforcesBoundedBucketStorageAndIgnoresUntrustedForwardedForByDefault() {
        AtomicReference<Instant> nowRef = new AtomicReference<>(Instant.parse("2027-01-10T10:00:00Z"));
        Clock mutableClock = mutableClock(nowRef);

        LoginRateLimitProperties props = new LoginRateLimitProperties();
        props.setMaxAccountFailures(2);
        props.setMaxIpFailures(5);
        props.setWindowSeconds(300L);
        props.setMaxEntries(4);

        LoginRateLimiter limiter = new LoginRateLimiter(props, mutableClock);

        for (int i = 0; i < 6; i++) {
            nowRef.set(nowRef.get().plusSeconds(1));
            limiter.recordAdminFailure("10.0.0." + i, "admin" + i);
        }

        assertThat(limiter.getTrackedBucketCount()).isLessThanOrEqualTo(4);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("203.0.113.5");
        request.addHeader("X-Forwarded-For", "198.51.100.1");
        assertThat(limiter.resolveClientIp(request)).isEqualTo("203.0.113.5");
    }

    private Clock mutableClock(AtomicReference<Instant> nowRef) {
        return new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return nowRef.get();
            }
        };
    }
}
