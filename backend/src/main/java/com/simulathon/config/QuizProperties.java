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
