package com.simulathon.dto;

import com.simulathon.entity.ParticipantRole;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record AdminTeamDetailResponse(
    UUID teamId,
    String teamRegistrationId,
    String teamName,
    String collegeName,
    int memberCount,
    OffsetDateTime registeredAt,
    OffsetDateTime updatedAt,
    AdminTeamMemberDto leader,
    List<AdminTeamMemberDto> members,
    List<AdminTeamPhaseSummaryDto> phaseStatuses
) {
    public record AdminTeamMemberDto(
        UUID participantId,
        String fullName,
        String email,
        String phone,
        String department,
        ParticipantRole role,
        OffsetDateTime createdAt
    ) {
    }

    public record AdminTeamPhaseSummaryDto(
        PhaseCode phaseCode,
        String phaseTitle,
        TeamPhaseEligibilityStatus eligibilityStatus,
        boolean shortlistedForNextRound,
        BigDecimal evaluationScore,
        String adminRemarks,
        OffsetDateTime decidedAt
    ) {
    }
}
