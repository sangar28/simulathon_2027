package com.simulathon.dto;

import com.simulathon.entity.OptionLabel;
import com.simulathon.entity.QuestionType;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record AdminQuizQuestionResponse(
    UUID id,
    UUID quizId,
    UUID importId,
    int questionOrder,
    String category,
    QuestionType questionType,
    String questionText,
    BigDecimal marks,
    BigDecimal negativeMarks,
    String explanation,
    boolean active,
    List<AdminQuizOptionDto> options,
    OffsetDateTime createdAt,
    OffsetDateTime updatedAt
) {
    public record AdminQuizOptionDto(
        UUID id,
        OptionLabel optionLabel,
        int optionOrder,
        String optionText,
        boolean correct
    ) {
    }
}
