package com.simulathon.dto;

import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record AdminQuizLeaderboardResponse(
    UUID quizId,
    String quizTitle,
    PhaseCode phaseCode,
    BigDecimal qualifyingMark,
    int page,
    int size,
    long totalTeams,
    int totalPages,
    List<LeaderboardEntryDto> entries,
    List<String> availableColleges,
    long qualifiedTeamsCount,
    long shortlistedTeamsCount,
    long rejectedTeamsCount,
    long pendingReviewTeamsCount
) {
    public record LeaderboardEntryDto(
        int rank,
        UUID teamId,
        String teamRegistrationId,
        String teamName,
        String collegeName,
        int totalRegisteredMembers,
        int attemptedMembersCount,
        int completedAttemptsCount,
        int absentMembersCount,
        BigDecimal totalScoreSum,
        BigDecimal teamAverageScore,
        BigDecimal qualifyingMark,
        boolean meetsQualifyingMark,
        TeamPhaseEligibilityStatus round1Status,
        boolean shortlistedForRound2,
        TeamPhaseEligibilityStatus round2EligibilityStatus
    ) {
    }
}
