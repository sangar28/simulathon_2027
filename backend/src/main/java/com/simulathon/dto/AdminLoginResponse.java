package com.simulathon.dto;

public record AdminLoginResponse(
        String accessToken,
        String tokenType,
        long expiresInMs,
        AdminSummaryDto admin
) {
}
