package com.simulathon.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties reserved for JWT authentication in a later milestone.
 * Secrets must be supplied via environment variables when JWT is enabled.
 */
@ConfigurationProperties(prefix = "app.security.jwt")
public class JwtProperties {

    private String issuer = "simulathon-2027";
    private long expirationMs = 86400000L;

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
