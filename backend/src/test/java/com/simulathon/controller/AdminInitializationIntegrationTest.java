package com.simulathon.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simulathon.dto.AdminLoginRequest;
import com.simulathon.entity.Admin;
import com.simulathon.entity.AdminRole;
import com.simulathon.repository.AdminRepository;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.TeamRepository;
import com.simulathon.service.AdminInitializationService;
import com.simulathon.service.AdminInitializationService.InitializationStatus;
import com.simulathon.service.TeamRegistrationIdGenerator;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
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
    "app.security.jwt.secret=simulathon-test-jwt-signing-key-minimum-64-bytes-long-for-security!",
    "app.security.admin-init.enabled=true",
    "app.security.admin-init.initial-username=  Bootstrap_Admin ",
    "app.security.admin-init.initial-password=BootstrapSecret#2027"
})
class AdminInitializationIntegrationTest {

    private static final AtomicReference<Admin> SAVED_ADMIN = new AtomicReference<>();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AdminInitializationService adminInitializationService;

    @Autowired
    private AdminRepository adminRepository;

    @MockitoBean
    private TeamRepository teamRepository;

    @MockitoBean
    private ParticipantRepository participantRepository;

    @MockitoBean
    private TeamRegistrationIdGenerator teamRegistrationIdGenerator;

    @TestConfiguration
    static class InitialAdminPersistenceMockConfig {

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
        AdminRepository testAdminRepository() {
            SAVED_ADMIN.set(null);
            AdminRepository mockRepo = mock(AdminRepository.class);
            when(mockRepo.count()).thenAnswer(inv -> SAVED_ADMIN.get() == null ? 0L : 1L);
            when(mockRepo.existsByUsernameIgnoreCase("bootstrap_admin"))
                    .thenAnswer(inv -> SAVED_ADMIN.get() != null);
            when(mockRepo.saveAndFlush(any(Admin.class))).thenAnswer(inv -> {
                Admin a = inv.getArgument(0);
                a.setId(UUID.randomUUID());
                SAVED_ADMIN.set(a);
                return a;
            });
            when(mockRepo.findByUsernameIgnoreCase("bootstrap_admin"))
                    .thenAnswer(inv -> Optional.ofNullable(SAVED_ADMIN.get()));
            return mockRepo;
        }
    }

    @Test
    void startupRunnerBootstrapsFirstAdminOnlyOnceAndAdminCanLogIn() throws Exception {
        Admin created = SAVED_ADMIN.get();
        assertThat(created).isNotNull();
        assertThat(created.getUsername()).isEqualTo("bootstrap_admin");
        assertThat(created.getRole()).isEqualTo(AdminRole.SUPER_ADMIN);
        assertThat(created.getPasswordHash()).startsWith("$2a$12$");
        verify(adminRepository, times(1)).saveAndFlush(any(Admin.class));

        // Re-running initialization must not create or overwrite existing admin
        assertThat(adminInitializationService.initializeFirstAdmin())
                .isEqualTo(InitializationStatus.ALREADY_EXISTS);
        verify(adminRepository, times(1)).saveAndFlush(any(Admin.class));

        // Bootstrapped admin authenticates successfully via POST /api/v1/public/auth/admin/login
        mockMvc.perform(post("/api/v1/public/auth/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AdminLoginRequest("bootstrap_admin", "BootstrapSecret#2027")
                        )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.admin.username").value("bootstrap_admin"))
                .andExpect(jsonPath("$.admin.role").value("SUPER_ADMIN"));

        // Ensure no public admin registration endpoint is exposed
        mockMvc.perform(post("/api/v1/public/auth/admin/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"rogue\",\"password\":\"RoguePass#1\"}"))
                .andExpect(status().isNotFound());
    }
}
