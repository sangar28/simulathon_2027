package com.simulathon.dto;

import com.simulathon.entity.ExamViolationPolicy;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.QuizStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminQuizCreateRequest(
    UUID phaseId,
    PhaseCode phaseCode,
    @NotBlank(message = "Quiz title is required")
    @Size(max = 200, message = "Quiz title must not exceed 200 characters")
    String title,
    String description,
    String instructions,
    QuizStatus status,
    @NotNull(message = "Duration in minutes is required")
    @Min(value = 1, message = "Duration must be at least 1 minute")
    @Max(value = 600, message = "Duration must not exceed 600 minutes")
    Integer durationMinutes,
    @NotNull(message = "Opening date and time is required")
    OffsetDateTime openAt,
    @NotNull(message = "Closing date and time is required")
    OffsetDateTime closeAt,
    @NotNull(message = "Total marks is required")
    @DecimalMin(value = "0.01", message = "Total marks must be greater than zero")
    BigDecimal totalMarks,
    @NotNull(message = "Default marks per question is required")
    @DecimalMin(value = "0.01", message = "Default marks per question must be greater than zero")
    BigDecimal defaultMarksPerQuestion,
    @DecimalMin(value = "0.00", message = "Qualifying mark cannot be negative")
    BigDecimal qualifyingMark,
    Boolean negativeMarkingEnabled,
    @DecimalMin(value = "0.00", message = "Default negative marks cannot be negative")
    BigDecimal defaultNegativeMarks,
    @Min(value = 1, message = "Maximum attempts must be at least 1")
    Integer maxAttempts,
    Boolean randomizeQuestions,
    Boolean randomizeOptions,
    Boolean zeroForUnanswered,
    Boolean resultsVisibleImmediately,
    Boolean fullscreenRequired,
    Boolean tabSwitchWarningsEnabled,
    @Min(value = 0, message = "Maximum permitted violations cannot be negative")
    @Max(value = 100, message = "Maximum permitted violations must not exceed 100")
    Integer maxPermittedViolations,
    ExamViolationPolicy violationResponsePolicy
) {
    public AdminQuizCreateRequest {
        title = title != null ? title.trim() : null;
    }

    public AdminQuizCreateRequest(
        UUID phaseId,
        PhaseCode phaseCode,
        String title,
        String description,
        String instructions,
        QuizStatus status,
        Integer durationMinutes,
        OffsetDateTime openAt,
        OffsetDateTime closeAt,
        BigDecimal totalMarks,
        BigDecimal defaultMarksPerQuestion,
        BigDecimal qualifyingMark,
        Boolean negativeMarkingEnabled,
        BigDecimal defaultNegativeMarks,
        Integer maxAttempts,
        Boolean randomizeQuestions,
        Boolean randomizeOptions,
        Boolean zeroForUnanswered,
        Boolean resultsVisibleImmediately
    ) {
        this(
            phaseId,
            phaseCode,
            title,
            description,
            instructions,
            status,
            durationMinutes,
            openAt,
            closeAt,
            totalMarks,
            defaultMarksPerQuestion,
            qualifyingMark,
            negativeMarkingEnabled,
            defaultNegativeMarks,
            maxAttempts,
            randomizeQuestions,
            randomizeOptions,
            zeroForUnanswered,
            resultsVisibleImmediately,
            null,
            null,
            null,
            null
        );
    }
}
