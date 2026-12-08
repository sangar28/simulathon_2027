package com.simulathon.dto;

import com.simulathon.entity.QuizAttemptStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Participant-facing completion receipt after manual or automatic quiz submission.
 * Exposes final score only when results are permitted to be visible.
 */
public record ParticipantQuizSubmissionResponse(
    UUID attemptId,
    UUID quizId,
    String quizTitle,
    int attemptNumber,
    QuizAttemptStatus status,
    OffsetDateTime startedAt,
    OffsetDateTime deadlineAt,
    OffsetDateTime submittedAt,
    boolean autoSubmitted,
    int totalQuestions,
    int answeredCount,
    boolean resultsAvailable,
    BigDecimal score,
    BigDecimal maxPossibleScore
) {
}
