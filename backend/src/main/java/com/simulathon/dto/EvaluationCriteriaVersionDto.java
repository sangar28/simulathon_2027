package com.simulathon.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record EvaluationCriteriaVersionDto(
    UUID id,
    int versionNumber,
    boolean active,
    boolean proposedDefault,
    BigDecimal totalWeight,
    String notes,
    String createdByAdminUsername,
    OffsetDateTime createdAt,
    List<CriterionItemDto> items
) {
    public record CriterionItemDto(
        UUID id,
        int displayOrder,
        String name,
        String description,
        BigDecimal weightPercent,
        BigDecimal maxScore
    ) {
    }
}
