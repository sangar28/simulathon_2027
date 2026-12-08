package com.simulathon.dto;

import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.ShortlistDecisionType;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminShortlistDecisionResponse(
    UUID teamId,
    String teamRegistrationId,
    String teamName,
    ShortlistDecisionType decision,
    TeamPhaseEligibilityStatus previousStatus,
    BigDecimal referenceScore,
    BigDecimal qualifyingThresholdSnapshot,
    String remarks,
    String decidedByAdminUsername,
    OffsetDateTime decidedAt,
    PhaseStatusDto sourcePhaseStatus,
    PhaseStatusDto targetPhaseStatus
) {
    public record PhaseStatusDto(
        UUID phaseId,
        PhaseCode phaseCode,
        TeamPhaseEligibilityStatus eligibilityStatus,
        boolean shortlistedForNextRound,
        BigDecimal evaluationScore,
        String adminRemarks,
        OffsetDateTime decidedAt
    ) {
    }
}
