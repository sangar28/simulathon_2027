package com.simulathon.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.simulathon.dto.ParticipantRegistrationRequest;
import com.simulathon.dto.TeamRegistrationRequest;
import com.simulathon.dto.TeamRegistrationResponse;
import com.simulathon.entity.Participant;
import com.simulathon.entity.ParticipantRole;
import com.simulathon.entity.Team;
import com.simulathon.exception.DuplicateResourceException;
import com.simulathon.exception.InvalidRegistrationException;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.TeamRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class TeamRegistrationServiceTest {

    private TeamRepository teamRepository;
    private ParticipantRepository participantRepository;
    private TeamRegistrationIdGenerator idGenerator;
    private PasswordEncoder passwordEncoder;
    private TeamRegistrationService service;

    @BeforeEach
    void setUp() {
        teamRepository = mock(TeamRepository.class);
        participantRepository = mock(ParticipantRepository.class);
        idGenerator = mock(TeamRegistrationIdGenerator.class);
        passwordEncoder = new BCryptPasswordEncoder(12);

        when(teamRepository.existsByTeamNameIgnoreCase(anyString())).thenReturn(false);
        when(participantRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(idGenerator.nextTeamRegistrationId()).thenReturn("TH27-SIM-0001");
        when(teamRepository.save(any(Team.class))).thenAnswer(inv -> {
            Team team = inv.getArgument(0);
            if (team.getId() == null) {
                team.setId(UUID.randomUUID());
            }
            return team;
        });
        when(participantRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        service = new TeamRegistrationService(
            teamRepository,
            participantRepository,
            new CollegeEligibilityValidator(),
            idGenerator,
            passwordEncoder
        );
    }

    @Test
    void registersThreeParticipantTeamWithSingleLeaderAndBCryptHashes() {
        TeamRegistrationRequest request = new TeamRegistrationRequest(
            "  Torque Titans  ",
            "  PSG College of Technology  ",
            participant("  Aarav Kumar  ", "  AARAV.Kumar@PSGTech.AC.IN  ", "9876543210", "Mechanical", "LeaderPass#123"),
            List.of(
                participant("Meera Nair", "meera@psgtech.ac.in", "+91 98765 43211", "Mechanical", "MemberPass#123"),
                participant("Rohan Das", "rohan@psgtech.ac.in", "98765-43212", "Robotics", "MemberPass#456")
            )
        );

        TeamRegistrationResponse response = service.registerTeam(request);

        assertThat(response.teamRegistrationId()).isEqualTo("TH27-SIM-0001");
        assertThat(response.teamName()).isEqualTo("Torque Titans");
        assertThat(response.participantCount()).isEqualTo(3);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Participant>> captor = ArgumentCaptor.forClass(List.class);
        verify(participantRepository).saveAll(captor.capture());

        List<Participant> saved = captor.getValue();
        assertThat(saved).hasSize(3);
        assertThat(saved.stream().filter(p -> p.getRole() == ParticipantRole.LEADER).count()).isEqualTo(1);
        assertThat(saved.stream().filter(p -> p.getRole() == ParticipantRole.MEMBER).count()).isEqualTo(2);

        Participant leader = saved.get(0);
        assertThat(leader.getEmail()).isEqualTo("aarav.kumar@psgtech.ac.in");
        assertThat(leader.getFullName()).isEqualTo("Aarav Kumar");
        assertThat(leader.getPasswordHash()).isNotEqualTo("LeaderPass#123");
        assertThat(leader.getPasswordHash()).startsWith("$2a$12$");
        assertThat(passwordEncoder.matches("LeaderPass#123", leader.getPasswordHash())).isTrue();

        assertThat(saved.get(1).getPhone()).isEqualTo("+919876543211");
        assertThat(saved.get(2).getPhone()).isEqualTo("9876543212");
    }

    @Test
    void registersFourParticipantTeamSuccessfully() {
        TeamRegistrationRequest request = new TeamRegistrationRequest(
            "Aero Builders",
            "Coimbatore Institute of Technology",
            participant("Leader One", "leader@cit.edu.in", "9876543201", "Mechanical", "SecretPass1!"),
            List.of(
                participant("Member Two", "m2@cit.edu.in", "9876543202", "Mechanical", "SecretPass2!"),
                participant("Member Three", "m3@cit.edu.in", "9876543203", "Mechatronics", "SecretPass3!"),
                participant("Member Four", "m4@cit.edu.in", "9876543204", "CAD", "SecretPass4!")
            )
        );

        TeamRegistrationResponse response = service.registerTeam(request);

        assertThat(response.participantCount()).isEqualTo(4);
        assertThat(response.teamRegistrationId()).matches("^TH27-SIM-\\d{4,}$");
    }

    @Test
    void rejectsTeamWithFewerThanThreeParticipants() {
        TeamRegistrationRequest request = new TeamRegistrationRequest(
            "Duo Team",
            "PSG College of Technology",
            participant("Leader One", "leader@psg.edu", "9876543201", "Mech", "SecretPass1!"),
            List.of(participant("Member Two", "m2@psg.edu", "9876543202", "Mech", "SecretPass2!"))
        );

        assertThatThrownBy(() -> service.registerTeam(request))
            .isInstanceOf(InvalidRegistrationException.class)
            .hasMessageContaining("3 to 4");

        verify(teamRepository, never()).save(any());
    }

    @Test
    void rejectsTeamWithMoreThanFourParticipants() {
        TeamRegistrationRequest request = new TeamRegistrationRequest(
            "Five Squad",
            "PSG College of Technology",
            participant("Leader One", "leader@psg.edu", "9876543201", "Mech", "SecretPass1!"),
            List.of(
                participant("Member Two", "m2@psg.edu", "9876543202", "Mech", "SecretPass2!"),
                participant("Member Three", "m3@psg.edu", "9876543203", "Mech", "SecretPass3!"),
                participant("Member Four", "m4@psg.edu", "9876543204", "Mech", "SecretPass4!"),
                participant("Member Five", "m5@psg.edu", "9876543205", "Mech", "SecretPass5!")
            )
        );

        assertThatThrownBy(() -> service.registerTeam(request))
            .isInstanceOf(InvalidRegistrationException.class)
            .hasMessageContaining("3 to 4");

        verify(teamRepository, never()).save(any());
    }

    @Test
    void rejectsDuplicateEmailsWithinSameTeamCaseInsensitively() {
        TeamRegistrationRequest request = new TeamRegistrationRequest(
            "Mech Innovators",
            "PSG College of Technology",
            participant("Leader One", "same.user@psg.edu", "9876543201", "Mech", "SecretPass1!"),
            List.of(
                participant("Member Two", "  SAME.USER@PSG.EDU  ", "9876543202", "Mech", "SecretPass2!"),
                participant("Member Three", "m3@psg.edu", "9876543203", "Mech", "SecretPass3!")
            )
        );

        assertThatThrownBy(() -> service.registerTeam(request))
            .isInstanceOf(DuplicateResourceException.class)
            .hasMessageContaining("within the team");

        verify(teamRepository, never()).save(any());
    }

    @Test
    void rejectsDuplicateEmailAlreadyInDatabase() {
        when(participantRepository.existsByEmailIgnoreCase("existing@psg.edu")).thenReturn(true);

        TeamRegistrationRequest request = new TeamRegistrationRequest(
            "Mech Innovators",
            "PSG College of Technology",
            participant("Leader One", "existing@psg.edu", "9876543201", "Mech", "SecretPass1!"),
            List.of(
                participant("Member Two", "m2@psg.edu", "9876543202", "Mech", "SecretPass2!"),
                participant("Member Three", "m3@psg.edu", "9876543203", "Mech", "SecretPass3!")
            )
        );

        assertThatThrownBy(() -> service.registerTeam(request))
            .isInstanceOf(DuplicateResourceException.class)
            .hasMessageContaining("already registered");

        verify(teamRepository, never()).save(any());
    }

    @Test
    void rejectsDuplicateTeamNameCaseInsensitively() {
        when(teamRepository.existsByTeamNameIgnoreCase("Torque Titans")).thenReturn(true);

        TeamRegistrationRequest request = new TeamRegistrationRequest(
            "Torque Titans",
            "PSG College of Technology",
            participant("Leader One", "l1@psg.edu", "9876543201", "Mech", "SecretPass1!"),
            List.of(
                participant("Member Two", "m2@psg.edu", "9876543202", "Mech", "SecretPass2!"),
                participant("Member Three", "m3@psg.edu", "9876543203", "Mech", "SecretPass3!")
            )
        );

        assertThatThrownBy(() -> service.registerTeam(request))
            .isInstanceOf(DuplicateResourceException.class)
            .hasMessageContaining("team name");

        verify(teamRepository, never()).save(any());
    }

    @Test
    void rejectsWeakPasswordInService() {
        TeamRegistrationRequest request = new TeamRegistrationRequest(
            "Mech Innovators",
            "PSG College of Technology",
            participant("Leader One", "l1@psg.edu", "9876543201", "Mech", "short"),
            List.of(
                participant("Member Two", "m2@psg.edu", "9876543202", "Mech", "SecretPass2!"),
                participant("Member Three", "m3@psg.edu", "9876543203", "Mech", "SecretPass3!")
            )
        );

        assertThatThrownBy(() -> service.registerTeam(request))
            .isInstanceOf(InvalidRegistrationException.class)
            .hasMessageContaining("Password");
    }

    @Test
    void rejectsPasswordsExceeding72Utf8Bytes() {
        String multiByteEmojiPassword = "🔐".repeat(20); // 20 chars, 80 UTF-8 bytes
        String multiByteLatinPassword = "é".repeat(40); // 40 chars, 80 UTF-8 bytes

        for (String oversizedPassword : List.of(multiByteEmojiPassword, multiByteLatinPassword, "a".repeat(73))) {
            TeamRegistrationRequest request = new TeamRegistrationRequest(
                "Mech Innovators",
                "PSG College of Technology",
                participant("Leader One", "l1@psg.edu", "9876543201", "Mech", oversizedPassword),
                List.of(
                    participant("Member Two", "m2@psg.edu", "9876543202", "Mech", "SecretPass2!"),
                    participant("Member Three", "m3@psg.edu", "9876543203", "Mech", "SecretPass3!")
                )
            );

            assertThatThrownBy(() -> service.registerTeam(request))
                .isInstanceOf(InvalidRegistrationException.class)
                .hasMessageContaining("72 UTF-8 bytes");
        }

        verify(teamRepository, never()).save(any());
    }

    @Test
    void acceptsExactly72Utf8BytePassword() {
        String exact72Bytes = "a".repeat(72);
        TeamRegistrationRequest request = new TeamRegistrationRequest(
            "Exact Bytes",
            "PSG College of Technology",
            participant("Leader One", "l1@psg.edu", "9876543201", "Mech", exact72Bytes),
            List.of(
                participant("Member Two", "m2@psg.edu", "9876543202", "Mech", "SecretPass2!"),
                participant("Member Three", "m3@psg.edu", "9876543203", "Mech", "SecretPass3!")
            )
        );

        TeamRegistrationResponse response = service.registerTeam(request);
        assertThat(response.participantCount()).isEqualTo(3);
    }

    @Test
    void rejectsSeceCollegeInService() {
        TeamRegistrationRequest request = new TeamRegistrationRequest(
            "Mech Innovators",
            "Sri Eshwar College of Engineering",
            participant("Leader One", "l1@gmail.com", "9876543201", "Mech", "SecretPass1!"),
            List.of(
                participant("Member Two", "m2@gmail.com", "9876543202", "Mech", "SecretPass2!"),
                participant("Member Three", "m3@gmail.com", "9876543203", "Mech", "SecretPass3!")
            )
        );

        assertThatThrownBy(() -> service.registerTeam(request))
            .isInstanceOf(InvalidRegistrationException.class)
            .hasMessageContaining("SECE");
    }

    @Test
    void formatsSequenceIdsWithFourDigitZeroPadding() {
        TeamRegistrationIdGenerator generator = new TeamRegistrationIdGenerator();
        assertThat(generator.formatRegistrationId(1)).isEqualTo("TH27-SIM-0001");
        assertThat(generator.formatRegistrationId(42)).isEqualTo("TH27-SIM-0042");
        assertThat(generator.formatRegistrationId(10000)).isEqualTo("TH27-SIM-10000");
    }

    private ParticipantRegistrationRequest participant(
        String fullName,
        String email,
        String phone,
        String department,
        String password
    ) {
        return new ParticipantRegistrationRequest(fullName, email, phone, department, password);
    }
}
