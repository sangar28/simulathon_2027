package com.simulathon.dto;

import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.PhaseStatus;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;

/**
 * Participant-facing stage status and own-team eligibility overview.
 * Excludes other teams' records, admin identities, and unpublished Round 2 problem content.
 */
public record ParticipantPhaseOverviewDto(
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
    TeamPhaseEligibilityStatus teamEligibilityStatus,
    String shortlistDecision,
    boolean shortlistedForNextRound,
    OffsetDateTime decidedAt,
    boolean round2Unlocked,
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
