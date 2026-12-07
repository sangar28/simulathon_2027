package com.simulathon.dto;

import java.util.UUID;

public record ParticipantSummaryDto(
        UUID id,
        String fullName,
        String email,
        String department,
        String role,
        UUID teamId,
        String teamRegistrationId,
        String teamName,
        String collegeName
) {
}
