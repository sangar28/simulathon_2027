package com.simulathon.dto;

import com.simulathon.entity.TeamPhaseEligibilityStatus;
import java.time.OffsetDateTime;

/**
 * Authoritative participant-safe summary of the authenticated team's Round 1 to Round 2
 * shortlist decision and Round 2 workspace readiness, independent of draft/disabled phase hiding.
 */
public record ParticipantShortlistStatusDto(
    String teamRegistrationId,
    String teamName,
    boolean isTeamLeader,
    String shortlistDecision,
    TeamPhaseEligibilityStatus round1EligibilityStatus,
    TeamPhaseEligibilityStatus round2EligibilityStatus,
    TeamPhaseEligibilityStatus round3EligibilityStatus,
    boolean round2Eligible,
    boolean round2PhasePublished,
    boolean round2Unlocked,
    OffsetDateTime decidedAt
) {
}
