package com.simulathon.dto;

import java.util.UUID;

public record AdminSummaryDto(
        UUID id,
        String username,
        String role
) {
}
