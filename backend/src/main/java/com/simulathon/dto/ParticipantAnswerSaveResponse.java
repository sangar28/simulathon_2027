package com.simulathon.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record ParticipantAnswerSaveResponse(
    UUID attemptId,
    UUID questionId,
    UUID selectedOptionId,
    int answeredCount,
    int totalQuestions,
    OffsetDateTime savedAt,
    OffsetDateTime deadlineAt
) {
}
