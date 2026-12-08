package com.simulathon.dto;

import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.PhaseStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminPhaseUpsertRequest(
    @NotBlank(message = "Phase title is required")
    @Size(max = 150, message = "Phase title must not exceed 150 characters")
    String title,
    String description,
    String instructions,
    @Size(max = 64, message = "Timezone must not exceed 64 characters")
    String timezone,
    OffsetDateTime startAt,
    OffsetDateTime endAt,
    @NotNull(message = "Phase status is required")
    PhaseStatus status,
    Boolean enabled,
    @Size(max = 200, message = "Problem statement title must not exceed 200 characters")
    String problemStatementTitle,
    String problemStatementContent,
    OffsetDateTime problemStatementPublishedAt,
    OffsetDateTime submissionOpenAt,
    OffsetDateTime submissionDeadlineAt,
    LocalDate eventDate,
    LocalTime reportingTime,
    LocalTime eventStartTime,
    LocalTime eventEndTime,
    @Size(max = 255, message = "Venue must not exceed 255 characters")
    String venue
) {
    public record Response(
        UUID id,
        PhaseCode phaseCode,
        int displayOrder,
        String title,
        String description,
        String instructions,
        String timezone,
        OffsetDateTime startAt,
        OffsetDateTime endAt,
        PhaseStatus status,
        boolean enabled,
        String problemStatementTitle,
        String problemStatementContent,
        OffsetDateTime problemStatementPublishedAt,
        OffsetDateTime submissionOpenAt,
        OffsetDateTime submissionDeadlineAt,
        LocalDate eventDate,
        LocalTime reportingTime,
        LocalTime eventStartTime,
        LocalTime eventEndTime,
        String venue,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
    ) {
    }
}
