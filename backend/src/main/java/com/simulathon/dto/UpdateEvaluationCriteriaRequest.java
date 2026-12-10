package com.simulathon.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record UpdateEvaluationCriteriaRequest(
    @Size(max = 500, message = "Notes must not exceed 500 characters")
    String notes,

    @NotEmpty(message = "At least one evaluation criterion is required")
    @Valid
    List<CriterionInput> items
) {
    public record CriterionInput(
        @NotBlank(message = "Criterion name is required")
        @Size(max = 150, message = "Criterion name must not exceed 150 characters")
        String name,

        @Size(max = 500, message = "Criterion description must not exceed 500 characters")
        String description,

        @NotNull(message = "Weight percentage is required")
        @DecimalMin(value = "0.01", message = "Weight percentage must be greater than zero")
        @DecimalMax(value = "100.00", message = "Weight percentage must not exceed 100")
        BigDecimal weightPercent,

        @NotNull(message = "Maximum score is required")
        @DecimalMin(value = "0.01", message = "Maximum score must be greater than zero")
        @DecimalMax(value = "1000.00", message = "Maximum score must not exceed 1000")
        BigDecimal maxScore
    ) {
    }
}
