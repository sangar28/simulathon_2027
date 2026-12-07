package com.simulathon.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateAdminStatusRequest(
        @NotNull(message = "Active status is required")
        Boolean active
) {
}
