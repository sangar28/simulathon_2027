package com.simulathon.dto;

import com.simulathon.entity.QuizImportStatus;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record QuizImportSummaryResponse(
    UUID id,
    UUID quizId,
    String originalFilename,
    long fileSizeBytes,
    String fileSha256,
    QuizImportStatus status,
    int totalRows,
    int validRows,
    int invalidRows,
    int importedCount,
    String uploadedByUsername,
    String confirmedByUsername,
    OffsetDateTime confirmedAt,
    OffsetDateTime createdAt,
    List<QuizImportPreviewResponse.ValidationErrorDto> errors
) {
}
