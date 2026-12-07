package com.simulathon.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record TeamRegistrationRequest(
    @NotBlank(message = "Team name is required")
    @Size(min = 2, max = 150, message = "Team name must be between 2 and 150 characters")
    String teamName,

    @NotBlank(message = "College name is required")
    @Size(min = 2, max = 255, message = "College name must be between 2 and 255 characters")
    String collegeName,

    @NotNull(message = "Team leader details are required")
    @Valid
    ParticipantRegistrationRequest leader,

    @NotNull(message = "Additional team members are required")
    @Size(
        min = 2,
        max = 3,
        message = "Additional members must contain 2 or 3 participants (total team size 3 to 4)"
    )
    @Valid
    List<@NotNull(message = "Member details must not be null") ParticipantRegistrationRequest> members
) {
    public TeamRegistrationRequest {
        teamName = teamName != null ? teamName.trim() : null;
        collegeName = collegeName != null ? collegeName.trim() : null;
    }
}
