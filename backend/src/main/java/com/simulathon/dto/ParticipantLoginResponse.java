package com.simulathon.dto;

public record ParticipantLoginResponse(
        String accessToken,
        String tokenType,
        long expiresInMs,
        ParticipantSummaryDto participant
) {
}
