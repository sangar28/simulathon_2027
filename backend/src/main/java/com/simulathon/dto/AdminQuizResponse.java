package com.simulathon.dto;

import com.simulathon.entity.ExamViolationPolicy;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.QuizStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminQuizResponse(
    UUID id,
    UUID phaseId,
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
    BigDecimal qualifyingMark,
    boolean negativeMarkingEnabled,
    BigDecimal defaultNegativeMarks,
    int maxAttempts,
    boolean randomizeQuestions,
    boolean randomizeOptions,
    boolean zeroForUnanswered,
    boolean resultsVisibleImmediately,
    boolean resultsPublished,
    OffsetDateTime resultsPublishedAt,
    long activeQuestionCount,
    long attemptCount,
    OffsetDateTime createdAt,
    OffsetDateTime updatedAt,
    boolean fullscreenRequired,
    boolean tabSwitchWarningsEnabled,
    int maxPermittedViolations,
    ExamViolationPolicy violationResponsePolicy
) {
}
