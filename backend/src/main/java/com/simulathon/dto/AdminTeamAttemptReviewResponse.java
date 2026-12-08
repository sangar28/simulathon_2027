package com.simulathon.dto;

import com.simulathon.entity.ParticipantRole;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.QuizAttemptStatus;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record AdminTeamAttemptReviewResponse(
    UUID quizId,
    String quizTitle,
    PhaseCode phaseCode,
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
    List<MemberAttemptDto> members
) {
    public record MemberAttemptDto(
        UUID participantId,
        String fullName,
        String email,
        String department,
        ParticipantRole role,
        String attemptStatus,
        UUID countedAttemptId,
        Integer countedAttemptNumber,
        BigDecimal individualScore,
        List<AttemptDetailDto> attempts
    ) {
    }

    public record AttemptDetailDto(
        UUID attemptId,
        int attemptNumber,
        QuizAttemptStatus status,
        OffsetDateTime startedAt,
        OffsetDateTime deadlineAt,
        OffsetDateTime submittedAt,
        boolean autoSubmitted,
        int answeredCount,
        int totalQuestions,
        BigDecimal score,
        BigDecimal maxPossibleScore,
        boolean usedInTeamScore
    ) {
    }
}
