package com.simulathon.dto;

import com.simulathon.entity.QuestionType;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Participant-facing MCQ question DTO. Intentionally omits correct option IDs and explanations.
 */
public record ParticipantQuizQuestionDto(
    UUID questionId,
    int displayOrder,
    String category,
    QuestionType questionType,
    String questionText,
    BigDecimal marks,
    BigDecimal negativeMarks,
    List<ParticipantQuizOptionDto> options,
    UUID selectedOptionId
) {
}
