package com.simulathon.dto;

import com.simulathon.entity.ExamViolationPolicy;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.QuizStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Participant-facing Round 1 quiz configuration and instructions summary.
 * Intentionally excludes question contents and answer keys.
 */
public record ParticipantQuizSummaryDto(
    UUID quizId,
    PhaseCode phaseCode,
    String phaseTitle,
    String title,
    String description,
    String instructions,
    QuizStatus status,
    int durationMinutes,
    OffsetDateTime openAt,
    OffsetDateTime closeAt,
    BigDecimal totalMarks,
    BigDecimal defaultMarksPerQuestion,
    boolean negativeMarkingEnabled,
    BigDecimal defaultNegativeMarks,
    int maxAttempts,
    long questionCount,
    boolean zeroForUnanswered,
    boolean resultsVisibleImmediately,
    boolean resultsPublished,
    boolean eligible,
    boolean canStartNewAttempt,
    int attemptsUsed,
    UUID activeAttemptId,
    OffsetDateTime activeAttemptDeadlineAt,
    OffsetDateTime serverTime,
    boolean fullscreenRequired,
    boolean tabSwitchWarningsEnabled,
    int maxPermittedViolations,
    ExamViolationPolicy violationResponsePolicy
) {
}
