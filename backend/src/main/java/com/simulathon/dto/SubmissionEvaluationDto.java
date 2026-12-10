package com.simulathon.dto;

import com.simulathon.entity.EvaluationStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record SubmissionEvaluationDto(
    UUID id,
    UUID criteriaVersionId,
    int criteriaVersionNumber,
    EvaluationStatus evaluationStatus,
    BigDecimal totalWeightedScore,
    String remarks,
    String evaluatedByAdminUsername,
    OffsetDateTime finalizedAt,
    OffsetDateTime createdAt,
    OffsetDateTime updatedAt,
    List<CriterionScoreSnapshotDto> criterionScores
) {
    public record CriterionScoreSnapshotDto(
        UUID criterionItemId,
        String criterionName,
        BigDecimal weightPercent,
        BigDecimal maxScore,
        BigDecimal awardedScore,
        BigDecimal weightedContribution,
        String comment
    ) {
    }
}
