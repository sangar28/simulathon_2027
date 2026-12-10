package com.simulathon.dto;

import com.simulathon.entity.PhaseSubmissionStatus;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record AdminRound2TeamListResponse(
    long totalEligibleTeams,
    long submittedCount,
    long draftCount,
    long notStartedCount,
    long evaluatedCount,
    long shortlistedForRound3Count,
    long rejectedForRound3Count,
    long filteredCount,
    int page,
    int size,
    int totalPages,
    List<String> availableColleges,
    List<AdminRound2TeamSummaryDto> teams
) {
    public record AdminRound2TeamSummaryDto(
        UUID teamId,
        String teamRegistrationId,
        String teamName,
        String collegeName,
        String teamLeaderName,
        String teamLeaderEmail,
        String teamLeaderPhone,
        int memberCount,
        UUID submissionId,
        String submissionTitle,
        PhaseSubmissionStatus submissionStatus,
        int uploadedFileCount,
        OffsetDateTime submittedAt,
        BigDecimal evaluationScore,
        boolean evaluationFinalized,
        TeamPhaseEligibilityStatus round2Status,
        boolean shortlistedForRound3,
        TeamPhaseEligibilityStatus round3Status
    ) {
    }
}
