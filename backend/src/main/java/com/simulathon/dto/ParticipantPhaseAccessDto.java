package com.simulathon.dto;

import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.PhaseStatus;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;

/**
 * Backend-gated phase access payload returned only when the participant's team
 * is authorized to enter the requested competition phase.
 */
public record ParticipantPhaseAccessDto(
    PhaseCode phaseCode,
    String title,
    String description,
    String instructions,
    String timezone,
    OffsetDateTime startAt,
    OffsetDateTime endAt,
    PhaseStatus status,
    TeamPhaseEligibilityStatus teamEligibilityStatus,
    String shortlistDecision,
    OffsetDateTime decidedAt,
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
    OffsetDateTime serverTime
) {
}
