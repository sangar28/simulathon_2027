package com.simulathon.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record SaveEvaluationRequest(
    @NotNull(message = "Criteria version ID is required")
    UUID criteriaVersionId,

    @NotEmpty(message = "Criterion scores are required")
    @Valid
    List<CriterionScoreInput> scores,

    @Size(max = 5000, message = "Remarks must not exceed 5000 characters")
    String remarks,

    boolean finalizeEvaluation
) {
    public record CriterionScoreInput(
        @NotNull(message = "Criterion item ID is required")
        UUID criterionItemId,

        @NotNull(message = "Awarded score is required")
        @DecimalMin(value = "0.00", message = "Awarded score cannot be negative")
        BigDecimal awardedScore,

        @Size(max = 1000, message = "Criterion comment must not exceed 1000 characters")
        String comment
    ) {
    }
}
