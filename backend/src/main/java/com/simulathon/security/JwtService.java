package com.simulathon.security;

import com.simulathon.config.JwtProperties;
import com.simulathon.entity.Admin;
import com.simulathon.entity.AdminRole;
import com.simulathon.entity.Participant;
import com.simulathon.entity.ParticipantRole;
import com.simulathon.entity.Team;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

/**
 * Issues and validates HS256-signed JWTs for authenticated participants and admins.
 */
@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);
    private static final int MIN_SECRET_BYTES = 32;
    private static final String EXPECTED_ALGORITHM = Jwts.SIG.HS256.getId();

    private final JwtProperties jwtProperties;
    private final Clock utcClock;
    private final Environment environment;

    @Autowired
    public JwtService(JwtProperties jwtProperties, Clock utcClock, Environment environment) {
        this.jwtProperties = jwtProperties;
        this.utcClock = utcClock;
        this.environment = environment;
    }

    public JwtService(JwtProperties jwtProperties, Clock utcClock) {
        this(jwtProperties, utcClock, null);
    }

    @PostConstruct
    void checkConfiguration() {
        boolean isProd = environment != null && environment.acceptsProfiles(Profiles.of("prod"));
        String secret = jwtProperties.getSecret();
        int secretBytes = secret == null ? 0 : secret.getBytes(StandardCharsets.UTF_8).length;

        if (secret == null || secret.isBlank() || secretBytes < MIN_SECRET_BYTES) {
            if (isProd) {
                log.error(
                    "SECURITY MISCONFIGURATION (prod): JWT_SECRET is missing or shorter than {} UTF-8 bytes; authentication endpoints will reject token issuance and verification until JWT_SECRET is configured.",
                    MIN_SECRET_BYTES
                );
            } else {
                log.warn(
                    "JWT signing secret is missing or shorter than {} UTF-8 bytes; configure JWT_SECRET before using authentication endpoints",
                    MIN_SECRET_BYTES
                );
            }
        }

        if (isBlank(jwtProperties.getIssuer()) || jwtProperties.getExpirationMs() <= 0) {
            if (isProd) {
                log.error("SECURITY MISCONFIGURATION (prod): JWT issuer must not be blank and expirationMs must be positive");
            } else {
                log.warn("JWT issuer must not be blank and expirationMs must be positive");
            }
        }
    }

    public String generateParticipantToken(Participant participant, Team team) {
        validateIssuanceConfiguration();
        Instant now = Instant.now(utcClock);
        Instant expiresAt = now.plusMillis(jwtProperties.getExpirationMs());

        return Jwts.builder()
            .subject(participant.getId().toString())
            .issuer(jwtProperties.getIssuer())
            .issuedAt(Date.from(now))
            .expiration(Date.from(expiresAt))
            .claim("accountType", "PARTICIPANT")
            .claim("role", participant.getRole().name())
            .claim("teamId", team.getId().toString())
            .claim("teamRegistrationId", team.getTeamRegistrationId())
            .claim("email", participant.getEmail())
            .signWith(resolveSigningKey(), Jwts.SIG.HS256)
            .compact();
    }

    public String generateAdminToken(Admin admin) {
        validateIssuanceConfiguration();
        Instant now = Instant.now(utcClock);
        Instant expiresAt = now.plusMillis(jwtProperties.getExpirationMs());
        AdminRole adminRole = admin.getRole() != null ? admin.getRole() : AdminRole.ADMIN;

        return Jwts.builder()
            .subject(admin.getId().toString())
            .issuer(jwtProperties.getIssuer())
            .issuedAt(Date.from(now))
            .expiration(Date.from(expiresAt))
            .claim("accountType", "ADMIN")
            .claim("role", adminRole.name())
            .claim("username", admin.getUsername())
            .signWith(resolveSigningKey(), Jwts.SIG.HS256)
            .compact();
    }

    public AuthenticatedUser parseAndValidate(String token) {
        if (isBlank(token)) {
            throw new JwtException("JWT token must not be blank");
        }
        if (isBlank(jwtProperties.getIssuer())) {
            throw new IllegalStateException("JWT issuer must not be blank");
        }

        Jws<Claims> jws = Jwts.parser()
            .verifyWith(resolveSigningKey())
            .requireIssuer(jwtProperties.getIssuer())
            .clock(() -> Date.from(Instant.now(utcClock)))
            .build()
            .parseSignedClaims(token);

        String algorithm = jws.getHeader().getAlgorithm();
        if (!EXPECTED_ALGORITHM.equals(algorithm)) {
            throw new JwtException("Unexpected JWT signing algorithm");
        }

        Claims claims = jws.getPayload();
        if (claims.getExpiration() == null || claims.getIssuedAt() == null) {
            throw new JwtException("Missing required JWT expiration or issued-at claim");
        }

        String subject = claims.getSubject();
        String accountType = claims.get("accountType", String.class);
        String role = claims.get("role", String.class);
        if (isBlank(subject) || isBlank(accountType) || isBlank(role)) {
            throw new JwtException("Missing required JWT identity claims");
        }

        UUID userId = parseUuidClaim(subject, "subject");

        if ("ADMIN".equals(accountType)) {
            AdminRole adminRole = parseAdminRole(role);
            String username = claims.get("username", String.class);
            if (isBlank(username)) {
                throw new JwtException("Missing admin username claim");
            }
            return new AuthenticatedUser(userId, "ADMIN", adminRole.name(), null, null, username);
        }

        if ("PARTICIPANT".equals(accountType)) {
            parseParticipantRole(role);
            String teamIdStr = claims.get("teamId", String.class);
            String teamRegistrationId = claims.get("teamRegistrationId", String.class);
            String email = claims.get("email", String.class);
            if (isBlank(teamIdStr) || isBlank(teamRegistrationId) || isBlank(email)) {
                throw new JwtException("Missing participant JWT claims");
            }
            UUID teamId = parseUuidClaim(teamIdStr, "teamId");
            return new AuthenticatedUser(
                userId,
                "PARTICIPANT",
                role,
                teamId,
                teamRegistrationId,
                email
            );
        }

        throw new JwtException("Unsupported accountType claim");
    }

    public long getExpirationMs() {
        return jwtProperties.getExpirationMs();
    }

    private void validateIssuanceConfiguration() {
        if (isBlank(jwtProperties.getIssuer())) {
            throw new IllegalStateException("JWT issuer must not be blank");
        }
        if (jwtProperties.getExpirationMs() <= 0) {
            throw new IllegalStateException("JWT expiration must be positive");
        }
    }

    private SecretKey resolveSigningKey() {
        String secret = jwtProperties.getSecret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("JWT signing secret (JWT_SECRET) is not configured");
        }
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                "JWT signing secret must be at least " + MIN_SECRET_BYTES + " UTF-8 bytes"
            );
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }

    private UUID parseUuidClaim(String rawUuid, String claimName) {
        try {
            return UUID.fromString(rawUuid);
        } catch (IllegalArgumentException ex) {
            throw new JwtException("Invalid UUID format in JWT claim: " + claimName, ex);
        }
    }

    private AdminRole parseAdminRole(String role) {
        try {
            return AdminRole.valueOf(role);
        } catch (IllegalArgumentException ex) {
            throw new JwtException("Invalid admin role claim", ex);
        }
    }

    private ParticipantRole parseParticipantRole(String role) {
        try {
            return ParticipantRole.valueOf(role);
        } catch (IllegalArgumentException ex) {
            throw new JwtException("Invalid participant role claim", ex);
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
