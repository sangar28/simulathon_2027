package com.simulathon.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simulathon.dto.AdminLoginRequest;
import com.simulathon.dto.CreateAdminRequest;
import com.simulathon.dto.ParticipantLoginRequest;
import com.simulathon.dto.ResetAdminPasswordRequest;
import com.simulathon.dto.UpdateAdminRequest;
import com.simulathon.dto.UpdateAdminStatusRequest;
import com.simulathon.entity.Admin;
import com.simulathon.entity.AdminRole;
import com.simulathon.entity.Participant;
import com.simulathon.entity.ParticipantRole;
import com.simulathon.entity.Team;
import com.simulathon.repository.AdminRepository;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.TeamRepository;
import com.simulathon.service.TeamRegistrationIdGenerator;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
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
class AdminManagementIntegrationTest {

    private static final Map<UUID, Admin> ADMIN_STORE = new ConcurrentHashMap<>();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private TeamRepository teamRepository;

    @MockitoBean
    private ParticipantRepository participantRepository;

    @MockitoBean
    private TeamRegistrationIdGenerator teamRegistrationIdGenerator;

    private Admin initialAdmin;
    private Team team;
    private Participant participant;

    @BeforeEach
    void setUp() {
        ADMIN_STORE.clear();

        initialAdmin = new Admin();
        initialAdmin.setId(UUID.randomUUID());
        initialAdmin.setUsername("primary_admin");
        initialAdmin.setPasswordHash(passwordEncoder.encode("PrimaryPass#2027"));
        initialAdmin.setRole(AdminRole.SUPER_ADMIN);
        initialAdmin.setActive(true);
        initialAdmin.setCreatedAt(OffsetDateTime.now(ZoneOffset.UTC));
        initialAdmin.setUpdatedAt(OffsetDateTime.now(ZoneOffset.UTC));
        ADMIN_STORE.put(initialAdmin.getId(), initialAdmin);

        team = new Team();
        team.setId(UUID.randomUUID());
        team.setTeamRegistrationId("TH27-SIM-0099");
        team.setTeamName("Torque Force");
        team.setCollegeName("CIT");

        participant = new Participant();
        participant.setId(UUID.randomUUID());
        participant.setTeam(team);
        participant.setFullName("Leader User");
        participant.setEmail("leader@cit.edu.in");
        participant.setPhone("9876543210");
        participant.setDepartment("Mechanical");
        participant.setPasswordHash(passwordEncoder.encode("LeaderPass#2027"));
        participant.setRole(ParticipantRole.LEADER);

        when(teamRepository.findByTeamRegistrationId("TH27-SIM-0099")).thenReturn(Optional.of(team));
        when(participantRepository.findByEmailIgnoreCase("leader@cit.edu.in")).thenReturn(Optional.of(participant));
    }

    @Test
    void fullAdminLifecycleRoleHierarchyPasswordResetStatusAndGuards() throws Exception {
        String superAdminToken = loginAdmin("primary_admin", "PrimaryPass#2027", "203.0.113.10", "SUPER_ADMIN");

        // SUPER_ADMIN creates regular ADMIN account
        MvcResult createResult = mockMvc.perform(post("/api/v1/admin/admins")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateAdminRequest("  Second_Admin ", "SecondPass#2027")
                        )))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("second_admin"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(content().string(not(containsString("passwordHash"))))
                .andExpect(content().string(not(containsString("SecondPass#2027"))))
                .andReturn();

        UUID secondAdminId = UUID.fromString(
                objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asText()
        );

        // Regular ADMIN logs in with ADMIN role
        String regularAdminToken = loginAdmin("second_admin", "SecondPass#2027", "203.0.113.11", "ADMIN");

        // Regular ADMIN retains access to standard /api/v1/admin/me but is forbidden on /api/v1/admin/admins/**
        mockMvc.perform(get("/api/v1/admin/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + regularAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));

        mockMvc.perform(get("/api/v1/admin/admins")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + regularAdminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/admin/admins")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + regularAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateAdminRequest("rogue_admin", "RoguePass#2027"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/admin/admins/" + initialAdmin.getId() + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + regularAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateAdminStatusRequest(false))))
                .andExpect(status().isForbidden());

        // SUPER_ADMIN lists and views admins
        mockMvc.perform(get("/api/v1/admin/admins")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(content().string(not(containsString("passwordHash"))));

        mockMvc.perform(get("/api/v1/admin/admins/" + initialAdmin.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("primary_admin"))
                .andExpect(jsonPath("$.role").value("SUPER_ADMIN"));

        // SUPER_ADMIN updates regular admin details and resets password
        mockMvc.perform(put("/api/v1/admin/admins/" + secondAdminId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateAdminRequest("second_admin_updated"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("second_admin_updated"));

        mockMvc.perform(patch("/api/v1/admin/admins/" + secondAdminId + "/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ResetAdminPasswordRequest("ResetSecret#2027"))))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("ResetSecret#2027"))));

        loginAdmin("second_admin_updated", "ResetSecret#2027", "203.0.113.12", "ADMIN");

        // Deactivate regular admin -> login must be rejected with 401
        mockMvc.perform(patch("/api/v1/admin/admins/" + secondAdminId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateAdminStatusRequest(false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(post("/api/v1/public/auth/admin/login")
                        .with(remoteIp("203.0.113.13"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AdminLoginRequest("second_admin_updated", "ResetSecret#2027")
                        )))
                .andExpect(status().isUnauthorized());

        // Self-deactivation / deactivating the final active SUPER_ADMIN must be prevented (409 Conflict)
        mockMvc.perform(patch("/api/v1/admin/admins/" + initialAdmin.getId() + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateAdminStatusRequest(false))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        // Reactivate second admin -> login succeeds again
        mockMvc.perform(patch("/api/v1/admin/admins/" + secondAdminId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateAdminStatusRequest(true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        String reactivatedToken = loginAdmin("second_admin_updated", "ResetSecret#2027", "203.0.113.14", "ADMIN");
        assertThat(reactivatedToken).isNotBlank();
    }

    @Test
    void enforcesAuthenticationAndAdminAuthorizationAcrossAllAdminManagementEndpoints() throws Exception {
        // Unauthenticated -> 401
        mockMvc.perform(get("/api/v1/admin/admins"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/admin/admins")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"new_admin\",\"password\":\"StrongPass#2027\"}"))
                .andExpect(status().isUnauthorized());

        // Participant token -> 403 Forbidden on all admin endpoints
        MvcResult participantLogin = mockMvc.perform(post("/api/v1/public/auth/participant/login")
                        .with(remoteIp("203.0.113.20"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ParticipantLoginRequest("TH27-SIM-0099", "leader@cit.edu.in", "LeaderPass#2027")
                        )))
                .andExpect(status().isOk())
                .andReturn();
        String participantToken = objectMapper.readTree(participantLogin.getResponse().getContentAsString())
                .get("accessToken").asText();

        UUID targetId = initialAdmin.getId();
        mockMvc.perform(get("/api/v1/admin/admins")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + participantToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/admins/" + targetId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + participantToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/admin/admins")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + participantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"new_admin\",\"password\":\"StrongPass#2027\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/admin/admins/" + targetId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + participantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"renamed_admin\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/admin/admins/" + targetId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + participantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/admin/admins/" + targetId + "/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + participantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"AnotherPass#2027\"}"))
                .andExpect(status().isForbidden());
    }

    private String loginAdmin(String username, String password, String ip, String expectedRole) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/public/auth/admin/login")
                        .with(remoteIp(ip))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AdminLoginRequest(username, password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.admin.role").value(expectedRole))
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private RequestPostProcessor remoteIp(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }

    @TestConfiguration
    static class InMemoryAdminRepoConfig {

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

        @Bean
        @Primary
        AdminRepository statefulMockAdminRepository() {
            AdminRepository repo = mock(AdminRepository.class);
            when(repo.count()).thenAnswer(inv -> (long) ADMIN_STORE.size());
            when(repo.countByActiveTrue()).thenAnswer(inv -> ADMIN_STORE.values().stream().filter(Admin::isActive).count());
            when(repo.countByRoleAndActiveTrue(any(AdminRole.class))).thenAnswer(inv -> {
                AdminRole role = inv.getArgument(0);
                return ADMIN_STORE.values().stream()
                    .filter(a -> a.isActive() && a.getRole() == role)
                    .count();
            });
            when(repo.findAllActiveForUpdate()).thenAnswer(inv -> ADMIN_STORE.values().stream()
                    .filter(Admin::isActive)
                    .toList());
            when(repo.findAllActiveByRoleForUpdate(any(AdminRole.class))).thenAnswer(inv -> {
                AdminRole role = inv.getArgument(0);
                return ADMIN_STORE.values().stream()
                    .filter(a -> a.isActive() && a.getRole() == role)
                    .toList();
            });
            when(repo.findById(any(UUID.class))).thenAnswer(inv -> Optional.ofNullable(ADMIN_STORE.get(inv.getArgument(0))));
            when(repo.findAllByOrderByCreatedAtAscUsernameAsc()).thenAnswer(inv -> ADMIN_STORE.values().stream()
                    .sorted(Comparator.comparing(Admin::getCreatedAt).thenComparing(Admin::getUsername))
                    .toList());
            when(repo.existsByUsernameIgnoreCase(any(String.class))).thenAnswer(inv -> {
                String target = inv.getArgument(0);
                return ADMIN_STORE.values().stream().anyMatch(a -> a.getUsername().equalsIgnoreCase(target));
            });
            when(repo.findByUsernameIgnoreCase(any(String.class))).thenAnswer(inv -> {
                String target = inv.getArgument(0);
                return ADMIN_STORE.values().stream().filter(a -> a.getUsername().equalsIgnoreCase(target)).findFirst();
            });
            when(repo.saveAndFlush(any(Admin.class))).thenAnswer(inv -> {
                Admin a = inv.getArgument(0);
                OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
                if (a.getId() == null) {
                    a.setId(UUID.randomUUID());
                    a.setCreatedAt(now);
                }
                a.setUpdatedAt(now);
                ADMIN_STORE.put(a.getId(), a);
                return a;
            });
            return repo;
        }
    }
}
