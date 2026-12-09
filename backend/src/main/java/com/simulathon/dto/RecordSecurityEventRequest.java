package com.simulathon.dto;

import com.simulathon.entity.QuizAttemptEventType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

/**
 * Participant client payload reporting a browser examination event.
 * Authoritative timestamps, counts, and policy outcomes are always computed server-side.
 */
public record RecordSecurityEventRequest(
    @NotNull(message = "Event type is required")
    QuizAttemptEventType eventType,
    @Size(max = 500, message = "Event details must not exceed 500 characters")
    String details,
    OffsetDateTime clientTimestamp
) {
    public RecordSecurityEventRequest {
        if (details != null) {
            details = details.trim();
            if (details.isEmpty()) {
                details = null;
            }
        }
    }
}
