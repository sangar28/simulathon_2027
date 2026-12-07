package com.simulathon.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateAdminRequest(
        @NotBlank(message = "Username is required")
        @Size(min = 3, max = 100, message = "Username must be between 3 and 100 characters")
        @Pattern(regexp = "^\\S+$", message = "Username must not contain whitespace")
        String username
) {
    public UpdateAdminRequest {
        username = username == null ? null : username.trim();
    }
}
