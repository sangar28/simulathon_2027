package com.simulathon.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration properties for quiz Excel imports and server-side attempt expiry sweeping.
 */
@Validated
@ConfigurationProperties(prefix = "app.quiz")
public class QuizProperties {

    @Valid
    private ImportSettings importSettings = new ImportSettings();

    @Valid
    private ExpirySweeper expirySweeper = new ExpirySweeper();

    @Valid
    private ExamSecuritySettings securitySettings = new ExamSecuritySettings();

    public ImportSettings getImportSettings() {
        return importSettings;
    }

    public void setImportSettings(ImportSettings importSettings) {
        this.importSettings = importSettings;
    }

    public ExpirySweeper getExpirySweeper() {
        return expirySweeper;
    }

    public void setExpirySweeper(ExpirySweeper expirySweeper) {
        this.expirySweeper = expirySweeper;
    }

    public ExamSecuritySettings getSecuritySettings() {
        return securitySettings;
    }

    public void setSecuritySettings(ExamSecuritySettings securitySettings) {
        this.securitySettings = securitySettings;
    }

    public static class ExamSecuritySettings {

        private boolean rateLimitEnabled = true;

        @Min(value = 1, message = "maxEventsPerMinutePerAttempt must be at least 1")
        @Max(value = 500, message = "maxEventsPerMinutePerAttempt must not exceed 500")
        private int maxEventsPerMinutePerAttempt = 24;

        @Min(value = 0, message = "duplicateWindowSeconds cannot be negative")
        @Max(value = 60, message = "duplicateWindowSeconds must not exceed 60")
        private int duplicateWindowSeconds = 2;

        public boolean isRateLimitEnabled() {
            return rateLimitEnabled;
        }

        public void setRateLimitEnabled(boolean rateLimitEnabled) {
            this.rateLimitEnabled = rateLimitEnabled;
        }

        public int getMaxEventsPerMinutePerAttempt() {
            return maxEventsPerMinutePerAttempt;
        }

        public void setMaxEventsPerMinutePerAttempt(int maxEventsPerMinutePerAttempt) {
            this.maxEventsPerMinutePerAttempt = maxEventsPerMinutePerAttempt;
        }

        public int getDuplicateWindowSeconds() {
            return duplicateWindowSeconds;
        }

        public void setDuplicateWindowSeconds(int duplicateWindowSeconds) {
            this.duplicateWindowSeconds = duplicateWindowSeconds;
        }
    }

    public static class ImportSettings {

        @Positive(message = "maxFileSizeBytes must be positive")
        @Max(value = 20_971_520L, message = "maxFileSizeBytes must not exceed 20 MB")
        private long maxFileSizeBytes = 5_242_880L;

        @Min(value = 1, message = "maxRows must be at least 1")
        @Max(value = 5000, message = "maxRows must not exceed 5000")
        private int maxRows = 500;

        public long getMaxFileSizeBytes() {
            return maxFileSizeBytes;
        }

        public void setMaxFileSizeBytes(long maxFileSizeBytes) {
            this.maxFileSizeBytes = maxFileSizeBytes;
        }

        public int getMaxRows() {
            return maxRows;
        }

        public void setMaxRows(int maxRows) {
            this.maxRows = maxRows;
        }
    }

    public static class ExpirySweeper {

        private boolean enabled = true;

        @Positive(message = "intervalMs must be positive")
        private long intervalMs = 15_000L;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public long getIntervalMs() {
            return intervalMs;
        }

        public void setIntervalMs(long intervalMs) {
            this.intervalMs = intervalMs;
        }
    }
}
