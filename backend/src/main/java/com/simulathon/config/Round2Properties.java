package com.simulathon.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Operational safeguards for Round 2 chunked uploads and session rate limiting.
 * File size limits, file counts, and allowed types come dynamically from PhaseSubmissionPolicy.
 */
@Validated
@ConfigurationProperties(prefix = "app.round2")
public class Round2Properties {

    /**
     * Chunk size for Drive resumable upload (must be a multiple of 256 KiB; defaults to 4 MiB).
     */
    @Min(262_144)
    @Max(16_777_216)
    private int uploadChunkSizeBytes = 4 * 1024 * 1024;

    /**
     * Pending upload session expiry before stale slots can be reclaimed.
     */
    @Min(5)
    @Max(1440)
    private int pendingSessionExpiryMinutes = 120;

    /**
     * Per-team upload initiation requests allowed per minute window.
     */
    @Min(1)
    @Max(300)
    private int maxUploadInitiationsPerMinute = 30;

    public int getUploadChunkSizeBytes() {
        return uploadChunkSizeBytes;
    }

    public void setUploadChunkSizeBytes(int uploadChunkSizeBytes) {
        this.uploadChunkSizeBytes = uploadChunkSizeBytes;
    }

    public int getPendingSessionExpiryMinutes() {
        return pendingSessionExpiryMinutes;
    }

    public void setPendingSessionExpiryMinutes(int pendingSessionExpiryMinutes) {
        this.pendingSessionExpiryMinutes = pendingSessionExpiryMinutes;
    }

    public int getMaxUploadInitiationsPerMinute() {
        return maxUploadInitiationsPerMinute;
    }

    public void setMaxUploadInitiationsPerMinute(int maxUploadInitiationsPerMinute) {
        this.maxUploadInitiationsPerMinute = maxUploadInitiationsPerMinute;
    }
}
