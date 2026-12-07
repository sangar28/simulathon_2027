package com.simulathon.dto;

import java.time.Instant;

public record HealthResponse(
    String status,
    String service,
    String profile,
    Instant timestamp,
    String timezone,
    DatabaseHealthDto database
) {
}
