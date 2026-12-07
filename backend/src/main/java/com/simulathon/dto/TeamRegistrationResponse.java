package com.simulathon.dto;

public record TeamRegistrationResponse(
    String teamRegistrationId,
    String teamName,
    String message,
    int participantCount
) {
}
