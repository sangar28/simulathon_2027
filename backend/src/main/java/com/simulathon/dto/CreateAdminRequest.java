package com.simulathon.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateAdminRequest(
        @NotBlank(message = "Username is required")
        @Size(min = 3, max = 100, message = "Username must be between 3 and 100 characters")
        @Pattern(regexp = "^\\S+$", message = "Username must not contain whitespace")
        String username,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
        @MaxUtf8Bytes(value = 72, message = "Password must not exceed 72 UTF-8 bytes")
        String password
) {
    public CreateAdminRequest {
        username = username == null ? null : username.trim();
    }

    @Override
    public String toString() {
        return "CreateAdminRequest[username=" + username + ", password=[PROTECTED]]";
    }
}
