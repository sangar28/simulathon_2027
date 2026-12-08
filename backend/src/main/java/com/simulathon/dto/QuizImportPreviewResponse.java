package com.simulathon.dto;

import com.simulathon.entity.OptionLabel;
import com.simulathon.entity.QuizImportStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record QuizImportPreviewResponse(
    UUID importId,
    UUID quizId,
    String originalFilename,
    long fileSizeBytes,
    String fileSha256,
    QuizImportStatus status,
    boolean readyToConfirm,
    int totalRows,
    int validRows,
    int invalidRows,
    List<ValidationErrorDto> errors,
    List<PreviewRowDto> previewRows,
    OffsetDateTime createdAt
) {
    public record ValidationErrorDto(
        int rowNumber,
        String field,
        String message
    ) {
    }

    public record PreviewRowDto(
        int rowNumber,
        String questionText,
        String optionA,
        String optionB,
        String optionC,
        String optionD,
        OptionLabel correctOption,
        BigDecimal marks,
        BigDecimal negativeMarks,
        String category
    ) {
    }
}
