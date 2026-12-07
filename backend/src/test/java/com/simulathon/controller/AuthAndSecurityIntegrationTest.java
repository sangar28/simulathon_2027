package com.simulathon.controller;

import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simulathon.config.JwtProperties;
import com.simulathon.dto.AdminLoginRequest;
import com.simulathon.dto.ParticipantLoginRequest;
import com.simulathon.entity.Admin;
import com.simulathon.entity.Participant;
import com.simulathon.entity.ParticipantRole;
import com.simulathon.entity.Team;
import com.simulathon.repository.AdminRepository;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.TeamRepository;
import com.simulathon.service.TeamRegistrationIdGenerator;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "DB_URL=jdbc:postgresql://localhost:5432/simulathon",
    "DB_USERNAME=",
    "DB_PASSWORD=",
    "spring.flyway.enabled=false",
    "app.security.jwt.secret=simulathon-test-jwt-signing-key-minimum-64-bytes-long-for-security!"
})
class AuthAndSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtProperties jwtProperties;

    @MockitoBean
    private TeamRepository teamRepository;

    @MockitoBean
    private ParticipantRepository participantRepository;

    @MockitoBean
    private AdminRepository adminRepository;

    @MockitoBean
    private TeamRegistrationIdGenerator teamRegistrationIdGenerator;

    private Team team;
    private Team otherTeam;
    private Participant leader;
    private Participant member;
    private Participant otherTeamMember;
    private Admin admin;

    @BeforeEach
    void setUp() {
        team = new Team();
        team.setId(UUID.randomUUID());
        team.setTeamRegistrationId("TH27-SIM-0010");
        team.setTeamName("Aero Dynamics");
        team.setCollegeName("Kumaraguru College of Technology");

        otherTeam = new Team();
        otherTeam.setId(UUID.randomUUID());
        otherTeam.setTeamRegistrationId("TH27-SIM-0011");
        otherTeam.setTeamName("Flow Builders");
        otherTeam.setCollegeName("PSG College of Technology");

        leader = new Participant();
        leader.setId(UUID.randomUUID());
        leader.setTeam(team);
        leader.setFullName("Leader One");
        leader.setEmail("leader@kct.ac.in");
        leader.setPhone("9876543210");
        leader.setDepartment("Mechanical");
        leader.setPasswordHash(passwordEncoder.encode("LeaderSecret#1"));
        leader.setRole(ParticipantRole.LEADER);

        member = new Participant();
        member.setId(UUID.randomUUID());
        member.setTeam(team);
        member.setFullName("Member Two");
        member.setEmail("member@kct.ac.in");
        member.setPhone("9876543211");
        member.setDepartment("Mechatronics");
        member.setPasswordHash(passwordEncoder.encode("MemberSecret#2"));
        member.setRole(ParticipantRole.MEMBER);

        otherTeamMember = new Participant();
        otherTeamMember.setId(UUID.randomUUID());
        otherTeamMember.setTeam(otherTeam);
        otherTeamMember.setFullName("Other Team Member");
        otherTeamMember.setEmail("outsider@psgtech.ac.in");
        otherTeamMember.setPhone("9876543212");
        otherTeamMember.setDepartment("Mechanical");
        otherTeamMember.setPasswordHash(passwordEncoder.encode("OutsiderPass#3"));
        otherTeamMember.setRole(ParticipantRole.LEADER);

        admin = new Admin();
        admin.setId(UUID.randomUUID());
        admin.setUsername("event_admin");
        admin.setPasswordHash(passwordEncoder.encode("AdminSecret#9"));

        when(teamRepository.findByTeamRegistrationId("TH27-SIM-0010")).thenReturn(Optional.of(team));
        when(teamRepository.findByTeamRegistrationId("TH27-SIM-0011")).thenReturn(Optional.of(otherTeam));
        when(participantRepository.findByEmailIgnoreCase("leader@kct.ac.in")).thenReturn(Optional.of(leader));
        when(participantRepository.findByEmailIgnoreCase("member@kct.ac.in")).thenReturn(Optional.of(member));
        when(participantRepository.findByEmailIgnoreCase("outsider@psgtech.ac.in")).thenReturn(Optional.of(otherTeamMember));
        when(adminRepository.findByUsernameIgnoreCase("event_admin")).thenReturn(Optional.of(admin));
    }

    @Test
    void participantLeaderLoginAndAuthorizationFlowIncludingLowercaseBearer() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/api/v1/public/auth/participant/login")
                        .with(remoteIp("198.51.100.1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ParticipantLoginRequest("th27-sim-0010", "LEADER@kct.ac.in", "LeaderSecret#1")
                        )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.participant.role").value("LEADER"))
                .andExpect(jsonPath("$.participant.teamRegistrationId").value("TH27-SIM-0010"))
                .andExpect(content().string(not(containsString("passwordHash"))))
                .andExpect(content().string(not(containsString("LeaderSecret#1"))))
                .andReturn();

        JsonNode json = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String jwt = json.get("accessToken").asText();

        mockMvc.perform(get("/api/v1/participant/me")
                        .header(HttpHeaders.AUTHORIZATION, "bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountType").value("PARTICIPANT"))
                .andExpect(jsonPath("$.role").value("LEADER"))
                .andExpect(jsonPath("$.teamRegistrationId").value("TH27-SIM-0010"))
                .andExpect(jsonPath("$.identifier").value("leader@kct.ac.in"));

        mockMvc.perform(get("/api/v1/admin/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"));
    }

    @Test
    void participantMemberLoginAndAuthorizationFlow() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/api/v1/public/auth/participant/login")
                        .with(remoteIp("198.51.100.2"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ParticipantLoginRequest("TH27-SIM-0010", "member@kct.ac.in", "MemberSecret#2")
                        )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.participant.role").value("MEMBER"))
                .andReturn();

        String jwt = objectMapper.readTree(loginResult.getResponse().getContentAsString()).get("accessToken").asText();

        mockMvc.perform(get("/api/v1/participant/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MEMBER"))
                .andExpect(jsonPath("$.identifier").value("member@kct.ac.in"));

        mockMvc.perform(get("/api/v1/admin/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminLoginAndAuthorizationFlow() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/api/v1/public/auth/admin/login")
                        .with(remoteIp("198.51.100.3"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AdminLoginRequest("Event_Admin", "AdminSecret#9")
                        )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.admin.username").value("event_admin"))
                .andExpect(jsonPath("$.admin.role").value("ADMIN"))
                .andExpect(content().string(not(containsString("passwordHash"))))
                .andExpect(content().string(not(containsString("AdminSecret#9"))))
                .andReturn();

        String jwt = objectMapper.readTree(loginResult.getResponse().getContentAsString()).get("accessToken").asText();

        mockMvc.perform(get("/api/v1/admin/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountType").value("ADMIN"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.identifier").value("event_admin"));

        mockMvc.perform(get("/api/v1/participant/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"));
    }

    @Test
    void rejectsWrongPasswordCrossTeamLoginAndValidationErrors() throws Exception {
        mockMvc.perform(post("/api/v1/public/auth/participant/login")
                        .with(remoteIp("198.51.100.4"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ParticipantLoginRequest("TH27-SIM-0010", "leader@kct.ac.in", "WrongPassword")
                        )))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"));

        // Valid participant credentials from team 0011 attempted against team 0010 must be rejected.
        mockMvc.perform(post("/api/v1/public/auth/participant/login")
                        .with(remoteIp("198.51.100.5"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ParticipantLoginRequest("TH27-SIM-0010", "outsider@psgtech.ac.in", "OutsiderPass#3")
                        )))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(post("/api/v1/public/auth/admin/login")
                        .with(remoteIp("198.51.100.6"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AdminLoginRequest("event_admin", "WrongPassword")
                        )))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(post("/api/v1/public/auth/participant/login")
                        .with(remoteIp("198.51.100.7"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamRegistrationId\":\"\",\"email\":\"not-an-email\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void rejectsMissingMalformedTamperedWrongSecretExpiredAndUnexpectedAlgorithmTokensWith401AndWwwAuthenticate()
            throws Exception {
        mockMvc.perform(get("/api/v1/participant/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Authentication required"));

        mockMvc.perform(get("/api/v1/admin/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer   "))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));

        mockMvc.perform(get("/api/v1/admin/me")
                        .header(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwYXNz"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));

        mockMvc.perform(get("/api/v1/participant/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-valid-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));

        Instant now = Instant.now();
        var key = Keys.hmacShaKeyFor(jwtProperties.getSecret().getBytes(StandardCharsets.UTF_8));

        String validMemberJwt = Jwts.builder()
                .subject(member.getId().toString())
                .issuer(jwtProperties.getIssuer())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(300)))
                .claim("accountType", "PARTICIPANT")
                .claim("role", "MEMBER")
                .claim("teamId", team.getId().toString())
                .claim("teamRegistrationId", team.getTeamRegistrationId())
                .claim("email", member.getEmail())
                .signWith(key, Jwts.SIG.HS256)
                .compact();

        String[] parts = validMemberJwt.split("\\.");
        String tamperedPayload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8)
                .replace("\"role\":\"MEMBER\"", "\"role\":\"LEADER\"");
        String tamperedJwt = parts[0] + "."
                + Base64.getUrlEncoder().withoutPadding().encodeToString(tamperedPayload.getBytes(StandardCharsets.UTF_8))
                + "." + parts[2];

        mockMvc.perform(get("/api/v1/participant/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tamperedJwt))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));

        String wrongSecretJwt = Jwts.builder()
                .subject(admin.getId().toString())
                .issuer(jwtProperties.getIssuer())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(300)))
                .claim("accountType", "ADMIN")
                .claim("role", "ADMIN")
                .claim("username", admin.getUsername())
                .signWith(Keys.hmacShaKeyFor("different-signing-key-at-least-32-bytes!".getBytes(StandardCharsets.UTF_8)),
                        Jwts.SIG.HS256)
                .compact();

        mockMvc.perform(get("/api/v1/admin/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + wrongSecretJwt))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));

        String hs384Token = Jwts.builder()
                .subject(admin.getId().toString())
                .issuer(jwtProperties.getIssuer())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(300)))
                .claim("accountType", "ADMIN")
                .claim("role", "ADMIN")
                .claim("username", admin.getUsername())
                .signWith(key, Jwts.SIG.HS384)
                .compact();

        mockMvc.perform(get("/api/v1/admin/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hs384Token))
                .andExpect(status().isUnauthorized());

        Instant past = now.minusSeconds(600);
        String expiredToken = Jwts.builder()
                .subject(admin.getId().toString())
                .issuer(jwtProperties.getIssuer())
                .issuedAt(Date.from(past.minusSeconds(60)))
                .expiration(Date.from(past))
                .claim("accountType", "ADMIN")
                .claim("role", "ADMIN")
                .claim("username", admin.getUsername())
                .signWith(key, Jwts.SIG.HS256)
                .compact();

        mockMvc.perform(get("/api/v1/admin/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
    }

    @Test
    void enforcesLoginRateLimitsWithoutBlockingIndependentClientsOrPublicEndpoints() throws Exception {
        String blockedIp = "198.51.100.50";
        String cleanIp = "198.51.100.51";

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/public/auth/participant/login")
                            .with(remoteIp(blockedIp))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(
                                    new ParticipantLoginRequest("TH27-SIM-0010", "leader@kct.ac.in", "WrongPass#" + i)
                            )))
                    .andExpect(status().isUnauthorized());
        }

        // 6th attempt from blockedIp must return 429 Too Many Requests
        mockMvc.perform(post("/api/v1/public/auth/participant/login")
                        .with(remoteIp(blockedIp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ParticipantLoginRequest("TH27-SIM-0010", "leader@kct.ac.in", "LeaderSecret#1")
                        )))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.message").value("Too many failed login attempts. Please try again later."));

        // Independent IP remains unaffected
        mockMvc.perform(post("/api/v1/public/auth/participant/login")
                        .with(remoteIp(cleanIp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ParticipantLoginRequest("TH27-SIM-0010", "leader@kct.ac.in", "LeaderSecret#1")
                        )))
                .andExpect(status().isOk());

        // Public registration & health remain unthrottled even for blockedIp and even with invalid Bearer token
        mockMvc.perform(post("/api/v1/public/registration")
                        .with(remoteIp(blockedIp))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/public/health")
                        .with(remoteIp(blockedIp))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token"))
                .andExpect(status().is(anyOf(is(200), is(503))));
    }

    @Test
    void enforcesAdminLoginRateLimit() throws Exception {
        String adminIp = "198.51.100.60";

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/public/auth/admin/login")
                            .with(remoteIp(adminIp))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(
                                    new AdminLoginRequest("event_admin", "WrongAdmin#" + i)
                            )))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/v1/public/auth/admin/login")
                        .with(remoteIp(adminIp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AdminLoginRequest("event_admin", "AdminSecret#9")
                        )))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.status").value(429));
    }

    private RequestPostProcessor remoteIp(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }

    @TestConfiguration
    static class NoOpTransactionManagerConfig {

        @Bean
        @Primary
        PlatformTransactionManager transactionManager() {
            return new AbstractPlatformTransactionManager() {
                @Override
                protected Object doGetTransaction() {
                    return new Object();
                }

                @Override
                protected void doBegin(Object transaction, TransactionDefinition definition) {
                }

                @Override
                protected void doCommit(DefaultTransactionStatus status) {
                }

                @Override
                protected void doRollback(DefaultTransactionStatus status) {
                }
            };
        }
    }
}
