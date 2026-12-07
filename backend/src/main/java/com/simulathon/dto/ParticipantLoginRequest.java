package com.simulathon.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record ParticipantLoginRequest(
        @NotBlank(message = "Team registration ID is required")
        String teamRegistrationId,

        @NotBlank(message = "Email is required")
        @Email(message = "Email must be valid")
        String email,

        @NotBlank(message = "Password is required")
        String password
) {
    public ParticipantLoginRequest {
        teamRegistrationId = teamRegistrationId == null ? null : teamRegistrationId.trim();
        email = email == null ? null : email.trim();
    }

    @Override
    public String toString() {
        return "ParticipantLoginRequest[teamRegistrationId=" + teamRegistrationId
                + ", email=" + email
                + ", password=[PROTECTED]]";
    }
}
