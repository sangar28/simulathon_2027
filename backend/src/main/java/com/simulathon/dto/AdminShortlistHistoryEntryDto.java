package com.simulathon.dto;

import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.ShortlistDecisionType;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminShortlistHistoryEntryDto(
    UUID decisionId,
    UUID teamId,
    String teamRegistrationId,
    String teamName,
    PhaseCode sourcePhaseCode,
    PhaseCode targetPhaseCode,
    ShortlistDecisionType decision,
    TeamPhaseEligibilityStatus previousStatus,
    TeamPhaseEligibilityStatus newStatus,
    BigDecimal referenceScore,
    BigDecimal qualifyingThresholdSnapshot,
    String remarks,
    UUID decidedByAdminId,
    String decidedByAdminUsername,
    OffsetDateTime decidedAt
) {
}
