package com.simulathon.dto;

import com.simulathon.entity.ShortlistDecisionType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record AdminShortlistDecisionRequest(
    @NotNull(message = "Shortlist decision is required (SHORTLISTED or REJECTED)")
    ShortlistDecisionType decision,
    @Size(max = 1000, message = "Remarks must not exceed 1000 characters")
    String remarks,
    UUID quizId
) {
    public AdminShortlistDecisionRequest {
        if (remarks != null) {
            remarks = remarks.trim();
            if (remarks.isEmpty()) {
                remarks = null;
            }
        }
    }
}
