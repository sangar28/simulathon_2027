package com.simulathon.dto;

import jakarta.validation.constraints.NotBlank;

public record AdminLoginRequest(
        @NotBlank(message = "Username is required")
        String username,

        @NotBlank(message = "Password is required")
        String password
) {
    public AdminLoginRequest {
        username = username == null ? null : username.trim();
    }

    @Override
    public String toString() {
        return "AdminLoginRequest[username=" + username + ", password=[PROTECTED]]";
    }
}
