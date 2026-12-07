package com.simulathon.config;

import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration properties for in-memory login rate limiting.
 * Note: This limiter is instance-local and resets on application restart; it does not provide
 * distributed rate limiting across multiple application replicas.
 */
@Validated
@ConfigurationProperties(prefix = "app.security.login-rate-limit")
public class LoginRateLimitProperties {

    private boolean enabled = true;

    @Positive(message = "maxAccountFailures must be positive")
    private int maxAccountFailures = 5;

    @Positive(message = "maxIpFailures must be positive")
    private int maxIpFailures = 20;

    @Positive(message = "windowSeconds must be positive")
    private long windowSeconds = 300L;

    @Positive(message = "maxEntries must be positive")
    private int maxEntries = 10000;

    private boolean trustForwardedFor = false;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getMaxAccountFailures() {
        return maxAccountFailures;
    }

    public void setMaxAccountFailures(int maxAccountFailures) {
        this.maxAccountFailures = maxAccountFailures;
    }

    public int getMaxIpFailures() {
        return maxIpFailures;
    }

    public void setMaxIpFailures(int maxIpFailures) {
        this.maxIpFailures = maxIpFailures;
    }

    public long getWindowSeconds() {
        return windowSeconds;
    }

    public void setWindowSeconds(long windowSeconds) {
        this.windowSeconds = windowSeconds;
    }

    public int getMaxEntries() {
        return maxEntries;
    }

    public void setMaxEntries(int maxEntries) {
        this.maxEntries = maxEntries;
    }

    public boolean isTrustForwardedFor() {
        return trustForwardedFor;
    }

    public void setTrustForwardedFor(boolean trustForwardedFor) {
        this.trustForwardedFor = trustForwardedFor;
    }
}
