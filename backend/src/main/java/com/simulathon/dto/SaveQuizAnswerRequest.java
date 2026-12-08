package com.simulathon.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record SaveQuizAnswerRequest(
    @NotNull(message = "Question ID is required")
    UUID questionId,
    UUID selectedOptionId
) {
}
