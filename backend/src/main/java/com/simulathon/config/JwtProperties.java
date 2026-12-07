package com.simulathon.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * JWT configuration properties bound from environment variables.
 * Signing secret must never be hardcoded and must be at least 32 UTF-8 bytes.
 */
@Validated
@ConfigurationProperties(prefix = "app.security.jwt")
public class JwtProperties {

    private String secret = "";

    @NotBlank(message = "JWT issuer must not be blank")
    private String issuer = "simulathon-2027";

    @Positive(message = "JWT expiration must be positive")
    private long expirationMs = 86400000L;

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public String getIssuer() {
        return issuer;
    }

    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }

    public long getExpirationMs() {
        return expirationMs;
    }

    public void setExpirationMs(long expirationMs) {
        this.expirationMs = expirationMs;
    }
}
