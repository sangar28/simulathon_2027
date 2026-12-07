package com.simulathon.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminResponseDto(
        UUID id,
        String username,
        String role,
        boolean active,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
