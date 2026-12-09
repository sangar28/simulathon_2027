package com.simulathon.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulathon.config.JwtProperties;
import com.simulathon.entity.Admin;
import com.simulathon.entity.AdminRole;
import com.simulathon.entity.Participant;
import com.simulathon.entity.ParticipantRole;
import com.simulathon.entity.Team;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.core.GrantedAuthority;

class JwtServiceTest {

    // 64-byte secret allows signing test tokens with HS256, HS384, and HS512 to test algorithm pinning.
    private static final String TEST_SECRET =
            "simulathon-unit-test-secret-minimum-64-bytes-long-for-hmac-tests!!";

    @Test
    void generatesHs256AndValidatesParticipantLeaderAndMemberTokens() {
        Clock fixedClock = Clock.fixed(Instant.parse("2027-01-10T10:00:00Z"), ZoneOffset.UTC);
        JwtService jwtService = new JwtService(properties(TEST_SECRET, "simulathon-2027", 3_600_000L), fixedClock);

        Team team = sampleTeam();
        Participant leader = sampleParticipant(team, "leader@psgtech.ac.in", ParticipantRole.LEADER);
        Participant member = sampleParticipant(team, "member@psgtech.ac.in", ParticipantRole.MEMBER);

        String leaderToken = jwtService.generateParticipantToken(leader, team);
        assertThat(decodeHeaderJson(leaderToken)).contains("\"alg\":\"HS256\"");

        AuthenticatedUser parsedLeader = jwtService.parseAndValidate(leaderToken);
        assertThat(parsedLeader.id()).isEqualTo(leader.getId());
        assertThat(parsedLeader.accountType()).isEqualTo("PARTICIPANT");
        assertThat(parsedLeader.role()).isEqualTo("LEADER");
        assertThat(parsedLeader.teamId()).isEqualTo(team.getId());
        assertThat(parsedLeader.teamRegistrationId()).isEqualTo("TH27-SIM-0001");
        assertThat(parsedLeader.identifier()).isEqualTo("leader@psgtech.ac.in");
        assertThat(parsedLeader.toAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_PARTICIPANT", "ROLE_LEADER");

        String memberToken = jwtService.generateParticipantToken(member, team);
        assertThat(decodeHeaderJson(memberToken)).contains("\"alg\":\"HS256\"");

        AuthenticatedUser parsedMember = jwtService.parseAndValidate(memberToken);
        assertThat(parsedMember.id()).isEqualTo(member.getId());
        assertThat(parsedMember.role()).isEqualTo("MEMBER");
        assertThat(parsedMember.toAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_PARTICIPANT", "ROLE_MEMBER");
    }

    @Test
    void generatesHs256AndValidatesAdminToken() {
        Clock fixedClock = Clock.fixed(Instant.parse("2027-01-10T10:00:00Z"), ZoneOffset.UTC);
        JwtService jwtService = new JwtService(properties(TEST_SECRET, "simulathon-2027", 3_600_000L), fixedClock);

        Admin admin = new Admin();
        admin.setId(UUID.randomUUID());
        admin.setUsername("superadmin");

        String adminToken = jwtService.generateAdminToken(admin);
        assertThat(decodeHeaderJson(adminToken)).contains("\"alg\":\"HS256\"");

        AuthenticatedUser parsed = jwtService.parseAndValidate(adminToken);
        assertThat(parsed.id()).isEqualTo(admin.getId());
        assertThat(parsed.accountType()).isEqualTo("ADMIN");
        assertThat(parsed.role()).isEqualTo("ADMIN");
        assertThat(parsed.teamId()).isNull();
        assertThat(parsed.teamRegistrationId()).isNull();
        assertThat(parsed.identifier()).isEqualTo("superadmin");
        assertThat(parsed.toAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_ADMIN");

        Admin superAdmin = new Admin();
        superAdmin.setId(UUID.randomUUID());
        superAdmin.setUsername("root_super");
        superAdmin.setRole(AdminRole.SUPER_ADMIN);
        AuthenticatedUser parsedSuper = jwtService.parseAndValidate(jwtService.generateAdminToken(superAdmin));
        assertThat(parsedSuper.role()).isEqualTo("SUPER_ADMIN");
        assertThat(parsedSuper.toAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_SUPER_ADMIN", "ROLE_ADMIN");
    }

    @Test
    void rejectsExpiredToken() {
        AtomicReference<Instant> nowRef = new AtomicReference<>(Instant.parse("2027-01-10T10:00:00Z"));
        Clock mutableClock = new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return nowRef.get();
            }
        };

        JwtService jwtService = new JwtService(properties(TEST_SECRET, "simulathon-2027", 60_000L), mutableClock);
        Admin admin = new Admin();
        admin.setId(UUID.randomUUID());
        admin.setUsername("admin");

        String token = jwtService.generateAdminToken(admin);
        nowRef.set(Instant.parse("2027-01-10T10:05:00Z"));

        assertThatThrownBy(() -> jwtService.parseAndValidate(token))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void rejectsMissingExpirationAndMissingIssuedAtClaims() {
        Clock fixedClock = Clock.fixed(Instant.parse("2027-01-10T10:00:00Z"), ZoneOffset.UTC);
        JwtService jwtService = new JwtService(properties(TEST_SECRET, "simulathon-2027", 3_600_000L), fixedClock);
        var key = Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8));
        Instant now = fixedClock.instant();

        String missingExpToken = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .issuer("simulathon-2027")
                .issuedAt(Date.from(now))
                .claim("accountType", "ADMIN")
                .claim("role", "ADMIN")
                .claim("username", "admin")
                .signWith(key, Jwts.SIG.HS256)
                .compact();

        assertThatThrownBy(() -> jwtService.parseAndValidate(missingExpToken))
                .isInstanceOf(JwtException.class)
                .hasMessageContaining("expiration");

        String missingIatToken = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .issuer("simulathon-2027")
                .expiration(Date.from(now.plusSeconds(600)))
                .claim("accountType", "ADMIN")
                .claim("role", "ADMIN")
                .claim("username", "admin")
                .signWith(key, Jwts.SIG.HS256)
                .compact();

        assertThatThrownBy(() -> jwtService.parseAndValidate(missingIatToken))
                .isInstanceOf(JwtException.class)
                .hasMessageContaining("issued-at");
    }

    @Test
    void rejectsUnexpectedSigningAlgorithmsIncludingHs384Hs512AndNone() {
        Clock fixedClock = Clock.fixed(Instant.parse("2027-01-10T10:00:00Z"), ZoneOffset.UTC);
        JwtService jwtService = new JwtService(properties(TEST_SECRET, "simulathon-2027", 3_600_000L), fixedClock);
        var key = Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8));
        Instant now = fixedClock.instant();

        String hs384Token = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .issuer("simulathon-2027")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(600)))
                .claim("accountType", "ADMIN")
                .claim("role", "ADMIN")
                .claim("username", "admin")
                .signWith(key, Jwts.SIG.HS384)
                .compact();

        assertThatThrownBy(() -> jwtService.parseAndValidate(hs384Token))
                .isInstanceOf(JwtException.class)
                .hasMessageContaining("Unexpected JWT signing algorithm");

        String hs512Token = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .issuer("simulathon-2027")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(600)))
                .claim("accountType", "ADMIN")
                .claim("role", "ADMIN")
                .claim("username", "admin")
                .signWith(key, Jwts.SIG.HS512)
                .compact();

        assertThatThrownBy(() -> jwtService.parseAndValidate(hs512Token))
                .isInstanceOf(JwtException.class)
                .hasMessageContaining("Unexpected JWT signing algorithm");

        String algNoneToken = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .issuer("simulathon-2027")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(600)))
                .claim("accountType", "ADMIN")
                .claim("role", "ADMIN")
                .claim("username", "admin")
                .compact();

        assertThatThrownBy(() -> jwtService.parseAndValidate(algNoneToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsWrongSignatureWrongIssuerAndTamperedPayload() {
        Clock fixedClock = Clock.fixed(Instant.parse("2027-01-10T10:00:00Z"), ZoneOffset.UTC);
        JwtService issuerOne = new JwtService(properties(TEST_SECRET, "simulathon-2027", 3_600_000L), fixedClock);
        JwtService differentSecret = new JwtService(
                properties("another-totally-different-signing-key-32b", "simulathon-2027", 3_600_000L),
                fixedClock
        );
        JwtService differentIssuer = new JwtService(
                properties(TEST_SECRET, "other-issuer", 3_600_000L),
                fixedClock
        );

        Team team = sampleTeam();
        Participant member = sampleParticipant(team, "member@psgtech.ac.in", ParticipantRole.MEMBER);
        String token = issuerOne.generateParticipantToken(member, team);

        assertThatThrownBy(() -> differentSecret.parseAndValidate(token))
                .isInstanceOf(JwtException.class);

        assertThatThrownBy(() -> differentIssuer.parseAndValidate(token))
                .isInstanceOf(JwtException.class);

        String[] parts = token.split("\\.");
        String decodedPayload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        String tamperedPayload = decodedPayload.replace("\"role\":\"MEMBER\"", "\"role\":\"LEADER\"");
        String tamperedToken = parts[0] + "."
                + Base64.getUrlEncoder().withoutPadding().encodeToString(tamperedPayload.getBytes(StandardCharsets.UTF_8))
                + "." + parts[2];

        assertThatThrownBy(() -> issuerOne.parseAndValidate(tamperedToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void wrapsMalformedUuidAndInvalidRoleClaimsAsJwtException() {
        Clock fixedClock = Clock.fixed(Instant.parse("2027-01-10T10:00:00Z"), ZoneOffset.UTC);
        JwtService jwtService = new JwtService(properties(TEST_SECRET, "simulathon-2027", 3_600_000L), fixedClock);
        var key = Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8));
        Instant now = fixedClock.instant();

        String badSubjectUuid = Jwts.builder()
                .subject("not-a-valid-uuid")
                .issuer("simulathon-2027")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(600)))
                .claim("accountType", "ADMIN")
                .claim("role", "ADMIN")
                .claim("username", "admin")
                .signWith(key, Jwts.SIG.HS256)
                .compact();

        assertThatThrownBy(() -> jwtService.parseAndValidate(badSubjectUuid))
                .isInstanceOf(JwtException.class);

        String badTeamUuid = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .issuer("simulathon-2027")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(600)))
                .claim("accountType", "PARTICIPANT")
                .claim("role", "LEADER")
                .claim("teamId", "bad-team-uuid")
                .claim("teamRegistrationId", "TH27-SIM-0001")
                .claim("email", "leader@psgtech.ac.in")
                .signWith(key, Jwts.SIG.HS256)
                .compact();

        assertThatThrownBy(() -> jwtService.parseAndValidate(badTeamUuid))
                .isInstanceOf(JwtException.class);

        String badRoleEnum = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .issuer("simulathon-2027")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(600)))
                .claim("accountType", "PARTICIPANT")
                .claim("role", "SUPERUSER")
                .claim("teamId", UUID.randomUUID().toString())
                .claim("teamRegistrationId", "TH27-SIM-0001")
                .claim("email", "leader@psgtech.ac.in")
                .signWith(key, Jwts.SIG.HS256)
                .compact();

        assertThatThrownBy(() -> jwtService.parseAndValidate(badRoleEnum))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void validatesJwtConfigurationConstraintsAndProdStartupCheck() {
        Clock fixedClock = Clock.fixed(Instant.parse("2027-01-10T10:00:00Z"), ZoneOffset.UTC);
        Admin admin = new Admin();
        admin.setId(UUID.randomUUID());
        admin.setUsername("admin");

        JwtService blankSecretService = new JwtService(properties("  ", "simulathon-2027", 3_600_000L), fixedClock);
        assertThatThrownBy(() -> blankSecretService.generateAdminToken(admin))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");

        JwtService shortSecretService = new JwtService(properties("too-short", "simulathon-2027", 3_600_000L), fixedClock);
        assertThatThrownBy(() -> shortSecretService.generateAdminToken(admin))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 UTF-8 bytes");

        JwtService blankIssuerService = new JwtService(properties(TEST_SECRET, "  ", 3_600_000L), fixedClock);
        assertThatThrownBy(() -> blankIssuerService.generateAdminToken(admin))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("issuer");
        assertThatThrownBy(() -> blankIssuerService.parseAndValidate("any.token.value"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("issuer");

        JwtService nonPositiveExpService = new JwtService(properties(TEST_SECRET, "simulathon-2027", 0L), fixedClock);
        assertThatThrownBy(() -> nonPositiveExpService.generateAdminToken(admin))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("positive");

        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        JwtService prodService = new JwtService(properties("", "simulathon-2027", 3_600_000L), fixedClock, prodEnv);
        prodService.checkConfiguration();
        assertThatThrownBy(() -> prodService.generateAdminToken(admin))
                .isInstanceOf(IllegalStateException.class);

        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        Set<ConstraintViolation<JwtProperties>> invalidViolations = validator.validate(
                properties(TEST_SECRET, " ", -10L)
        );
        assertThat(invalidViolations).hasSize(2);
    }

    private String decodeHeaderJson(String jwt) {
        String headerPart = jwt.split("\\.")[0];
        return new String(Base64.getUrlDecoder().decode(headerPart), StandardCharsets.UTF_8);
    }

    private JwtProperties properties(String secret, String issuer, long expirationMs) {
        JwtProperties props = new JwtProperties();
        props.setSecret(secret);
        props.setIssuer(issuer);
        props.setExpirationMs(expirationMs);
        return props;
    }

    private Team sampleTeam() {
        Team team = new Team();
        team.setId(UUID.randomUUID());
        team.setTeamRegistrationId("TH27-SIM-0001");
        team.setTeamName("Torque Titans");
        team.setCollegeName("PSG College of Technology");
        return team;
    }

    private Participant sampleParticipant(Team team, String email, ParticipantRole role) {
        Participant p = new Participant();
        p.setId(UUID.randomUUID());
        p.setTeam(team);
        p.setFullName("Test User");
        p.setEmail(email);
        p.setPhone("9876543210");
        p.setDepartment("Mechanical");
        p.setRole(role);
        return p;
    }
}
