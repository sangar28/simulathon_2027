package com.simulathon.dto;

import com.simulathon.entity.ParticipantRole;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.QuizAttemptEventType;
import com.simulathon.entity.QuizAttemptStatus;
import com.simulathon.entity.QuizEventSeverity;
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
    List<MemberAttemptDto> members,
    int totalSecurityEvents,
    int flaggedAttemptsCount,
    boolean hasFlaggedAttempts
) {
    public AdminTeamAttemptReviewResponse {
        totalScoreSum = totalScoreSum != null ? totalScoreSum : BigDecimal.ZERO;
        teamAverageScore = teamAverageScore != null ? teamAverageScore : BigDecimal.ZERO;
        qualifyingMark = qualifyingMark != null ? qualifyingMark : BigDecimal.ZERO;
        members = members != null ? List.copyOf(members) : List.of();
    }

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
        List<AttemptDetailDto> attempts,
        int totalSecurityEvents,
        int tabSwitchCount,
        int fullscreenExitCount,
        boolean flaggedForReview
    ) {
        public MemberAttemptDto {
            individualScore = individualScore != null ? individualScore : BigDecimal.ZERO;
            attempts = attempts != null ? List.copyOf(attempts) : List.of();
        }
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
        boolean usedInTeamScore,
        int suspiciousEventCount,
        int tabSwitchCount,
        int fullscreenExitCount,
        boolean flaggedForReview,
        String reviewFlagReason,
        List<SecurityEventDto> securityEvents
    ) {
        public AttemptDetailDto {
            securityEvents = securityEvents != null ? List.copyOf(securityEvents) : List.of();
        }
    }

    public record SecurityEventDto(
        UUID eventId,
        QuizAttemptEventType eventType,
        QuizEventSeverity severity,
        String eventDetails,
        OffsetDateTime occurredAt
    ) {
    }
}
