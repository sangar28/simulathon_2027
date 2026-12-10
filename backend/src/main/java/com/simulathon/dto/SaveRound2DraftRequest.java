package com.simulathon.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SaveRound2DraftRequest(
    @NotBlank(message = "Submission title is required")
    @Size(max = 200, message = "Submission title must not exceed 200 characters")
    String title,

    @Size(max = 10000, message = "Summary must not exceed 10000 characters")
    String summary,

    @Size(max = 5000, message = "Notes must not exceed 5000 characters")
    String notes,

    @Size(max = 1000, message = "Deliverable URL must not exceed 1000 characters")
    String deliverableUrl
) {
    public SaveRound2DraftRequest {
        if (title != null) {
            title = title.trim();
        }
        if (summary != null) {
            summary = summary.trim();
            if (summary.isEmpty()) summary = null;
        }
        if (notes != null) {
            notes = notes.trim();
            if (notes.isEmpty()) notes = null;
        }
        if (deliverableUrl != null) {
            deliverableUrl = deliverableUrl.trim();
            if (deliverableUrl.isEmpty()) deliverableUrl = null;
        }
    }
}
