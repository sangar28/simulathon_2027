package com.simulathon.dto;

import com.simulathon.entity.ExamViolationPolicy;
import com.simulathon.entity.QuizAttemptStatus;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Participant-facing active or submitted quiz attempt snapshot without answer keys.
 */
public record ParticipantQuizAttemptViewDto(
    UUID attemptId,
    UUID quizId,
    String quizTitle,
    int attemptNumber,
    QuizAttemptStatus status,
    OffsetDateTime startedAt,
    int durationMinutesSnapshot,
    OffsetDateTime deadlineAt,
    OffsetDateTime submittedAt,
    boolean autoSubmitted,
    int totalQuestions,
    int answeredCount,
    List<ParticipantQuizQuestionDto> questions,
    OffsetDateTime serverTime,
    boolean fullscreenRequired,
    boolean tabSwitchWarningsEnabled,
    int maxPermittedViolations,
    ExamViolationPolicy violationResponsePolicy,
    int violationCount,
    int tabSwitchCount,
    int fullscreenExitCount,
    boolean flaggedForReview
) {
}
