package com.simulathon.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simulathon.dto.ParticipantRegistrationRequest;
import com.simulathon.dto.TeamRegistrationRequest;
import com.simulathon.entity.Team;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.TeamRepository;
import com.simulathon.service.TeamRegistrationIdGenerator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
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
    "spring.flyway.enabled=false"
})
class PublicRegistrationControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private TeamRepository teamRepository;

    @MockitoBean
    private ParticipantRepository participantRepository;

    @MockitoBean
    private TeamRegistrationIdGenerator teamRegistrationIdGenerator;

    @BeforeEach
    void setUp() {
        when(teamRepository.existsByTeamNameIgnoreCase(anyString())).thenReturn(false);
        when(participantRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(teamRegistrationIdGenerator.nextTeamRegistrationId()).thenReturn("TH27-SIM-0007");
        when(teamRepository.save(any(Team.class))).thenAnswer(inv -> {
            Team t = inv.getArgument(0);
            t.setId(UUID.randomUUID());
            return t;
        });
        when(participantRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void postRegistrationReturns201AndExcludesPasswordsFromResponse() throws Exception {
        TeamRegistrationRequest payload = new TeamRegistrationRequest(
            "Gearheads",
            "Kumaraguru College of Technology",
            member("Leader A", "leadera@kct.ac.in", "9876543210", "Mechanical", "StrongPass#1"),
            List.of(
                member("Member B", "memberb@kct.ac.in", "9876543211", "Mechanical", "StrongPass#2"),
                member("Member C", "memberc@kct.ac.in", "9876543212", "Mechatronics", "StrongPass#3")
            )
        );

        mockMvc.perform(
                post("/api/v1/public/registration")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(payload))
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.teamRegistrationId").value("TH27-SIM-0007"))
            .andExpect(jsonPath("$.teamName").value("Gearheads"))
            .andExpect(jsonPath("$.participantCount").value(3))
            .andExpect(jsonPath("$.message").value("Team registered successfully"))
            .andExpect(content().string(not(containsString("StrongPass"))));
    }

    @Test
    void postRegistrationReturns400OnInvalidEmailAndWeakPassword() throws Exception {
        TeamRegistrationRequest payload = new TeamRegistrationRequest(
            "Gearheads",
            "Kumaraguru College of Technology",
            member("Leader A", "not-an-email", "9876543210", "Mechanical", "short"),
            List.of(
                member("Member B", "memberb@kct.ac.in", "9876543211", "Mechanical", "StrongPass#2"),
                member("Member C", "memberc@kct.ac.in", "9876543212", "Mechanical", "StrongPass#3")
            )
        );

        mockMvc.perform(
                post("/api/v1/public/registration")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(payload))
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.validationErrors['leader.email']").exists())
            .andExpect(jsonPath("$.validationErrors['leader.password']").exists());
    }

    @Test
    void postRegistrationReturns400ForTwoParticipants() throws Exception {
        TeamRegistrationRequest payload = new TeamRegistrationRequest(
            "Small Team",
            "Kumaraguru College of Technology",
            member("Leader A", "leadera@kct.ac.in", "9876543210", "Mechanical", "StrongPass#1"),
            List.of(
                member("Member B", "memberb@kct.ac.in", "9876543211", "Mechanical", "StrongPass#2")
            )
        );

        mockMvc.perform(
                post("/api/v1/public/registration")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(payload))
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.validationErrors.members").exists());
    }

    @Test
    void postRegistrationReturns400ForFiveParticipants() throws Exception {
        TeamRegistrationRequest payload = new TeamRegistrationRequest(
            "Large Team",
            "Kumaraguru College of Technology",
            member("Leader A", "leadera@kct.ac.in", "9876543210", "Mechanical", "StrongPass#1"),
            List.of(
                member("Member B", "memberb@kct.ac.in", "9876543211", "Mechanical", "StrongPass#2"),
                member("Member C", "memberc@kct.ac.in", "9876543212", "Mechanical", "StrongPass#3"),
                member("Member D", "memberd@kct.ac.in", "9876543213", "Mechanical", "StrongPass#4"),
                member("Member E", "membere@kct.ac.in", "9876543214", "Mechanical", "StrongPass#5")
            )
        );

        mockMvc.perform(
                post("/api/v1/public/registration")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(payload))
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.validationErrors.members").exists());
    }

    @Test
    void postRegistrationReturns400ForSeceCollege() throws Exception {
        TeamRegistrationRequest payload = new TeamRegistrationRequest(
            "Eshwar Team",
            "Sri Eshwar College of Engineering",
            member("Leader A", "leadera@gmail.com", "9876543210", "Mechanical", "StrongPass#1"),
            List.of(
                member("Member B", "memberb@gmail.com", "9876543211", "Mechanical", "StrongPass#2"),
                member("Member C", "memberc@gmail.com", "9876543212", "Mechanical", "StrongPass#3")
            )
        );

        mockMvc.perform(
                post("/api/v1/public/registration")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(payload))
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.message").value(containsString("SECE")));
    }

    @Test
    void postRegistrationReturns409OnDuplicateEmailInDatabase() throws Exception {
        when(participantRepository.existsByEmailIgnoreCase("memberb@kct.ac.in")).thenReturn(true);

        TeamRegistrationRequest payload = new TeamRegistrationRequest(
            "Gearheads",
            "Kumaraguru College of Technology",
            member("Leader A", "leadera@kct.ac.in", "9876543210", "Mechanical", "StrongPass#1"),
            List.of(
                member("Member B", "memberb@kct.ac.in", "9876543211", "Mechanical", "StrongPass#2"),
                member("Member C", "memberc@kct.ac.in", "9876543212", "Mechanical", "StrongPass#3")
            )
        );

        mockMvc.perform(
                post("/api/v1/public/registration")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(payload))
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void postRegistrationReturns400OnPasswordExceeding72Utf8Bytes() throws Exception {
        TeamRegistrationRequest payload = new TeamRegistrationRequest(
            "Gearheads",
            "Kumaraguru College of Technology",
            member("Leader A", "leadera@kct.ac.in", "9876543210", "Mechanical", "🔐".repeat(20)),
            List.of(
                member("Member B", "memberb@kct.ac.in", "9876543211", "Mechanical", "StrongPass#2"),
                member("Member C", "memberc@kct.ac.in", "9876543212", "Mechanical", "StrongPass#3")
            )
        );

        mockMvc.perform(
                post("/api/v1/public/registration")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(payload))
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.validationErrors['leader.password']").value("Password must not exceed 72 UTF-8 bytes"));
    }

    @Test
    void postRegistrationReturnsSanitized409WhenUniqueIndexConstraintFires() throws Exception {
        when(teamRepository.save(any(Team.class))).thenThrow(
            new DataIntegrityViolationException(
                "ERROR: duplicate key value violates unique constraint \"uk_teams_team_name_lower\" Detail: Key (lower(team_name::text))=(gearheads) already exists."
            )
        );

        TeamRegistrationRequest payload = new TeamRegistrationRequest(
            "Gearheads",
            "Kumaraguru College of Technology",
            member("Leader A", "leadera@kct.ac.in", "9876543210", "Mechanical", "StrongPass#1"),
            List.of(
                member("Member B", "memberb@kct.ac.in", "9876543211", "Mechanical", "StrongPass#2"),
                member("Member C", "memberc@kct.ac.in", "9876543212", "Mechanical", "StrongPass#3")
            )
        );

        mockMvc.perform(
                post("/api/v1/public/registration")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(payload))
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.status").value(409))
            .andExpect(jsonPath("$.message").value("A team with this team name is already registered"))
            .andExpect(content().string(not(containsString("duplicate key"))))
            .andExpect(content().string(not(containsString("uk_teams_team_name_lower"))));
    }

    @Test
    void concurrentDuplicateTeamNameRegistrationsReturnOne201AndOne409() throws Exception {
        Set<String> committedTeamNames = ConcurrentHashMap.newKeySet();
        when(teamRepository.save(any(Team.class))).thenAnswer(inv -> {
            Team team = inv.getArgument(0);
            String lowerName = team.getTeamName().toLowerCase(Locale.ROOT);
            if (!committedTeamNames.add(lowerName)) {
                throw new DataIntegrityViolationException(
                    "could not execute statement; constraint [uk_teams_team_name_lower]"
                );
            }
            team.setId(UUID.randomUUID());
            return team;
        });

        TeamRegistrationRequest firstPayload = new TeamRegistrationRequest(
            "Race Team",
            "Kumaraguru College of Technology",
            member("Leader A", "leadera1@kct.ac.in", "9876543210", "Mechanical", "StrongPass#1"),
            List.of(
                member("Member B", "memberb1@kct.ac.in", "9876543211", "Mechanical", "StrongPass#2"),
                member("Member C", "memberc1@kct.ac.in", "9876543212", "Mechanical", "StrongPass#3")
            )
        );
        TeamRegistrationRequest secondPayload = new TeamRegistrationRequest(
            "RACE TEAM",
            "PSG College of Technology",
            member("Leader D", "leaderd2@psg.ac.in", "9876543213", "Mechanical", "StrongPass#1"),
            List.of(
                member("Member E", "membere2@psg.ac.in", "9876543214", "Mechanical", "StrongPass#2"),
                member("Member F", "memberf2@psg.ac.in", "9876543215", "Mechanical", "StrongPass#3")
            )
        );

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        try {
            Future<Integer> f1 = pool.submit(() -> {
                ready.countDown();
                go.await();
                return mockMvc.perform(
                    post("/api/v1/public/registration")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(firstPayload))
                ).andReturn().getResponse().getStatus();
            });
            Future<Integer> f2 = pool.submit(() -> {
                ready.countDown();
                go.await();
                return mockMvc.perform(
                    post("/api/v1/public/registration")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(secondPayload))
                ).andReturn().getResponse().getStatus();
            });

            ready.await();
            go.countDown();

            List<Integer> statuses = List.of(f1.get(), f2.get());
            assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        } finally {
            pool.shutdownNow();
        }
    }

    private ParticipantRegistrationRequest member(
        String fullName,
        String email,
        String phone,
        String department,
        String password
    ) {
        return new ParticipantRegistrationRequest(fullName, email, phone, department, password);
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
