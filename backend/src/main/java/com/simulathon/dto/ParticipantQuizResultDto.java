package com.simulathon.dto;

import com.simulathon.entity.QuizAttemptStatus;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Participant-facing Round 1 score summary gated by result publication settings.
 */
public record ParticipantQuizResultDto(
    UUID quizId,
    String quizTitle,
    boolean resultsAvailable,
    BigDecimal individualScore,
    BigDecimal maxPossibleScore,
    BigDecimal teamAverageScore,
    BigDecimal qualifyingMark,
    Boolean meetsQualifyingMark,
    TeamPhaseEligibilityStatus round1Status,
    boolean shortlistedForRound2,
    boolean hasCompletedAttempt,
    QuizAttemptStatus latestAttemptStatus,
    int attemptsUsed,
    int maxAttempts,
    Integer totalRegisteredMembers,
    Integer attemptedMembersCount,
    Integer completedAttemptsCount,
    Integer absentMembersCount,
    BigDecimal totalScoreSum
) {
}
