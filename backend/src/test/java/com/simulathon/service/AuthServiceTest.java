package com.simulathon.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.simulathon.config.JwtProperties;
import com.simulathon.dto.AdminLoginRequest;
import com.simulathon.dto.AdminLoginResponse;
import com.simulathon.dto.ParticipantLoginRequest;
import com.simulathon.dto.ParticipantLoginResponse;
import com.simulathon.entity.Admin;
import com.simulathon.entity.Participant;
import com.simulathon.entity.ParticipantRole;
import com.simulathon.entity.Team;
import com.simulathon.exception.InvalidCredentialsException;
import com.simulathon.repository.AdminRepository;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.TeamRepository;
import com.simulathon.security.AuthenticatedUser;
import com.simulathon.security.JwtService;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String TEST_SECRET = "simulathon-auth-service-test-secret-32b";

    @Mock
    private TeamRepository teamRepository;

    @Mock
    private ParticipantRepository participantRepository;

    @Mock
    private AdminRepository adminRepository;

    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = spy(new BCryptPasswordEncoder(4));
        JwtProperties properties = new JwtProperties();
        properties.setSecret(TEST_SECRET);
        properties.setIssuer("simulathon-2027");
        properties.setExpirationMs(3_600_000L);
        jwtService = new JwtService(properties, Clock.systemUTC());
        authService = new AuthService(teamRepository, participantRepository, adminRepository, passwordEncoder, jwtService);
    }

    @Test
    void loginParticipantSucceedsForLeaderAndNormalizesLookupInputs() {
        Team team = createTeam("TH27-SIM-0001", "Gearheads", "PSG Tech");
        Participant leader = createParticipant(team, "Aarav Kumar", "aarav@psgtech.ac.in", "LeaderPass#1", ParticipantRole.LEADER);

        when(teamRepository.findByTeamRegistrationId("TH27-SIM-0001")).thenReturn(Optional.of(team));
        when(participantRepository.findByEmailIgnoreCase("aarav@psgtech.ac.in")).thenReturn(Optional.of(leader));

        ParticipantLoginResponse response = authService.loginParticipant(
                new ParticipantLoginRequest("  th27-sim-0001  ", "  Aarav@PsgTech.ac.in  ", "LeaderPass#1")
        );

        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresInMs()).isEqualTo(3_600_000L);
        assertThat(response.participant().id()).isEqualTo(leader.getId());
        assertThat(response.participant().role()).isEqualTo("LEADER");
        assertThat(response.participant().teamRegistrationId()).isEqualTo("TH27-SIM-0001");

        AuthenticatedUser claims = jwtService.parseAndValidate(response.accessToken());
        assertThat(claims.id()).isEqualTo(leader.getId());
        assertThat(claims.accountType()).isEqualTo("PARTICIPANT");
        assertThat(claims.role()).isEqualTo("LEADER");
        assertThat(claims.teamId()).isEqualTo(team.getId());
        assertThat(claims.identifier()).isEqualTo("aarav@psgtech.ac.in");
    }

    @Test
    void loginParticipantSucceedsForMember() {
        Team team = createTeam("TH27-SIM-0002", "SimSolvers", "CIT");
        Participant member = createParticipant(team, "Divya S", "divya@cit.edu.in", "MemberPass#2", ParticipantRole.MEMBER);

        when(teamRepository.findByTeamRegistrationId("TH27-SIM-0002")).thenReturn(Optional.of(team));
        when(participantRepository.findByEmailIgnoreCase("divya@cit.edu.in")).thenReturn(Optional.of(member));

        ParticipantLoginResponse response = authService.loginParticipant(
                new ParticipantLoginRequest("TH27-SIM-0002", "divya@cit.edu.in", "MemberPass#2")
        );

        assertThat(response.participant().role()).isEqualTo("MEMBER");
        AuthenticatedUser claims = jwtService.parseAndValidate(response.accessToken());
        assertThat(claims.role()).isEqualTo("MEMBER");
    }

    @Test
    void loginParticipantRejectsUnknownAndCrossTeamAttemptsWithTimingProtection() {
        Team teamOne = createTeam("TH27-SIM-0001", "Team One", "PSG Tech");
        Team teamTwo = createTeam("TH27-SIM-0002", "Team Two", "CIT");
        Participant participantInTeamTwo = createParticipant(
                teamTwo, "Bob S", "bob@cit.edu.in", "CorrectPass#1", ParticipantRole.MEMBER
        );

        when(teamRepository.findByTeamRegistrationId("TH27-SIM-9999")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> authService.loginParticipant(
                new ParticipantLoginRequest("TH27-SIM-9999", "bob@cit.edu.in", "CorrectPass#1")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid team registration ID, email, or password");

        when(teamRepository.findByTeamRegistrationId("TH27-SIM-0001")).thenReturn(Optional.of(teamOne));
        when(participantRepository.findByEmailIgnoreCase("unknown@cit.edu.in")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> authService.loginParticipant(
                new ParticipantLoginRequest("TH27-SIM-0001", "unknown@cit.edu.in", "CorrectPass#1")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid team registration ID, email, or password");

        when(participantRepository.findByEmailIgnoreCase("bob@cit.edu.in")).thenReturn(Optional.of(participantInTeamTwo));
        assertThatThrownBy(() -> authService.loginParticipant(
                new ParticipantLoginRequest("TH27-SIM-0001", "bob@cit.edu.in", "CorrectPass#1")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid team registration ID, email, or password");

        when(teamRepository.findByTeamRegistrationId("TH27-SIM-0002")).thenReturn(Optional.of(teamTwo));
        assertThatThrownBy(() -> authService.loginParticipant(
                new ParticipantLoginRequest("TH27-SIM-0002", "bob@cit.edu.in", "WrongPass#1")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid team registration ID, email, or password");

        // Dummy BCrypt work ran on missing team, missing participant, and cross-team mismatch (plus real work on wrong pass = 4 checks).
        verify(passwordEncoder, times(4)).matches(anyString(), anyString());

        String over72BytesPassword = "a".repeat(73);
        assertThatThrownBy(() -> authService.loginParticipant(
                new ParticipantLoginRequest("TH27-SIM-0002", "bob@cit.edu.in", over72BytesPassword)))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void loginAdminSucceedsAndUsesDummyHashOnMissingAdmin() {
        Admin admin = new Admin();
        admin.setId(UUID.randomUUID());
        admin.setUsername("simulathon_admin");
        admin.setPasswordHash(passwordEncoder.encode("AdminPass#2027"));

        when(adminRepository.findByUsernameIgnoreCase("simulathon_admin")).thenReturn(Optional.of(admin));
        when(adminRepository.findByUsernameIgnoreCase("missing_admin")).thenReturn(Optional.empty());

        AdminLoginResponse response = authService.loginAdmin(
                new AdminLoginRequest("  Simulathon_Admin ", "AdminPass#2027")
        );

        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.admin().username()).isEqualTo("simulathon_admin");
        assertThat(response.admin().role()).isEqualTo("ADMIN");

        AuthenticatedUser claims = jwtService.parseAndValidate(response.accessToken());
        assertThat(claims.id()).isEqualTo(admin.getId());
        assertThat(claims.accountType()).isEqualTo("ADMIN");
        assertThat(claims.role()).isEqualTo("ADMIN");

        assertThatThrownBy(() -> authService.loginAdmin(new AdminLoginRequest("simulathon_admin", "WrongPass")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid username or password");

        assertThatThrownBy(() -> authService.loginAdmin(new AdminLoginRequest("missing_admin", "AdminPass#2027")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid username or password");

        admin.setActive(false);
        assertThatThrownBy(() -> authService.loginAdmin(new AdminLoginRequest("simulathon_admin", "AdminPass#2027")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid username or password");

        verify(passwordEncoder, times(3)).matches(eq("AdminPass#2027"), anyString());
        verify(passwordEncoder, times(4)).matches(anyString(), anyString());
    }

    private Team createTeam(String regId, String teamName, String collegeName) {
        Team team = new Team();
        team.setId(UUID.randomUUID());
        team.setTeamRegistrationId(regId);
        team.setTeamName(teamName);
        team.setCollegeName(collegeName);
        return team;
    }

    private Participant createParticipant(
            Team team,
            String fullName,
            String email,
            String rawPassword,
            ParticipantRole role
    ) {
        Participant participant = new Participant();
        participant.setId(UUID.randomUUID());
        participant.setTeam(team);
        participant.setFullName(fullName);
        participant.setEmail(email);
        participant.setPhone("9876543210");
        participant.setDepartment("Mechanical");
        participant.setPasswordHash(passwordEncoder.encode(rawPassword));
        participant.setRole(role);
        return participant;
    }
}
