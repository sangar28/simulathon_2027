package com.simulathon.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record TeamQuizScoreSummaryDto(
    UUID quizId,
    UUID teamId,
    String teamRegistrationId,
    String teamName,
    int totalRegisteredMembers,
    int attemptedMembersCount,
    int completedAttemptsCount,
    int absentMembersCount,
    BigDecimal totalScoreSum,
    BigDecimal teamAverageScore,
    BigDecimal qualifyingMarkSnapshot,
    boolean meetsQualifyingMark,
    boolean shortlistedForRound2
) {
}
