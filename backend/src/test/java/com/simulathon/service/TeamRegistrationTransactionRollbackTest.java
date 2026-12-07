package com.simulathon.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.simulathon.dto.ParticipantRegistrationRequest;
import com.simulathon.dto.TeamRegistrationRequest;
import com.simulathon.entity.Team;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.TeamRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

@SpringBootTest
@TestPropertySource(properties = {
    "DB_URL=jdbc:postgresql://localhost:5432/simulathon",
    "DB_USERNAME=",
    "DB_PASSWORD=",
    "spring.flyway.enabled=false"
})
class TeamRegistrationTransactionRollbackTest {

    @Autowired
    private TeamRegistrationService teamRegistrationService;

    @Autowired
    private RecordingTransactionManager transactionManager;

    @MockitoBean
    private TeamRepository teamRepository;

    @MockitoBean
    private ParticipantRepository participantRepository;

    @MockitoBean
    private TeamRegistrationIdGenerator teamRegistrationIdGenerator;

    @Test
    void rollsBackTransactionWhenParticipantSaveFails() {
        transactionManager.reset();

        when(teamRepository.existsByTeamNameIgnoreCase(anyString())).thenReturn(false);
        when(participantRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(teamRegistrationIdGenerator.nextTeamRegistrationId()).thenReturn("TH27-SIM-0099");
        when(teamRepository.save(any(Team.class))).thenAnswer(inv -> {
            Team team = inv.getArgument(0);
            team.setId(UUID.randomUUID());
            return team;
        });
        when(participantRepository.saveAll(anyList()))
            .thenThrow(new DataIntegrityViolationException("Simulated participant insert failure"));

        TeamRegistrationRequest request = new TeamRegistrationRequest(
            "Rollback Team",
            "PSG College of Technology",
            new ParticipantRegistrationRequest("Leader", "l@psg.edu", "9876543210", "Mech", "StrongPass#1"),
            List.of(
                new ParticipantRegistrationRequest("Member 1", "m1@psg.edu", "9876543211", "Mech", "StrongPass#2"),
                new ParticipantRegistrationRequest("Member 2", "m2@psg.edu", "9876543212", "Mech", "StrongPass#3")
            )
        );

        assertThatThrownBy(() -> teamRegistrationService.registerTeam(request))
            .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(transactionManager.rollbackCount).isEqualTo(1);
        assertThat(transactionManager.commitCount).isZero();
    }

    @TestConfiguration
    static class RecordingTxConfig {

        @Bean
        @Primary
        RecordingTransactionManager transactionManager() {
            return new RecordingTransactionManager();
        }
    }

    static class RecordingTransactionManager extends AbstractPlatformTransactionManager {

        int commitCount;
        int rollbackCount;

        void reset() {
            commitCount = 0;
            rollbackCount = 0;
        }

        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            commitCount++;
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            rollbackCount++;
        }
    }
}
