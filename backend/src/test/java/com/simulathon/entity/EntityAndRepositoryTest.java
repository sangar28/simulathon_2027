package com.simulathon.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.simulathon.repository.AdminRepository;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.TeamRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = {
    "DB_URL=jdbc:postgresql://localhost:5432/simulathon",
    "DB_USERNAME=",
    "DB_PASSWORD=",
    "spring.flyway.enabled=false"
})
class EntityAndRepositoryTest {

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private ParticipantRepository participantRepository;

    @Autowired
    private AdminRepository adminRepository;

    @Test
    void repositoriesAreRegisteredInApplicationContext() {
        assertThat(teamRepository).isNotNull();
        assertThat(participantRepository).isNotNull();
        assertThat(adminRepository).isNotNull();
    }

    @Test
    void passwordHashIsExcludedFromToStringAndJsonSerialization() throws Exception {
        Team team = new Team();
        team.setId(UUID.randomUUID());
        team.setTeamRegistrationId("TH27-SIM-0001");
        team.setTeamName("Torque Titans");
        team.setCollegeName("PSG College of Technology");

        Participant leader = new Participant();
        leader.setId(UUID.randomUUID());
        leader.setFullName("Aarav Kumar");
        leader.setEmail("aarav@psgtech.ac.in");
        leader.setPhone("9876543210");
        leader.setDepartment("Mechanical Engineering");
        leader.setPasswordHash("$2a$10$secretHashValue");
        leader.setRole(ParticipantRole.LEADER);

        team.addParticipant(leader);

        Admin admin = new Admin();
        admin.setId(UUID.randomUUID());
        admin.setUsername("superadmin");
        admin.setPasswordHash("$2a$10$adminSecretHash");

        assertThat(leader.toString()).doesNotContain("secretHashValue");
        assertThat(admin.toString()).doesNotContain("adminSecretHash");

        ObjectMapper mapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        String teamJson = mapper.writeValueAsString(team);
        String participantJson = mapper.writeValueAsString(leader);
        String adminJson = mapper.writeValueAsString(admin);

        assertThat(teamJson)
            .contains("TH27-SIM-0001")
            .contains("aarav@psgtech.ac.in")
            .doesNotContain("secretHashValue")
            .doesNotContain("passwordHash");
        assertThat(participantJson)
            .doesNotContain("secretHashValue")
            .doesNotContain("passwordHash");
        assertThat(adminJson)
            .contains("superadmin")
            .doesNotContain("adminSecretHash")
            .doesNotContain("passwordHash");
    }
}
