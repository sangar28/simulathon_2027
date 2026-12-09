package com.simulathon.service;

import com.simulathon.dto.AdminLoginRequest;
import com.simulathon.dto.AdminLoginResponse;
import com.simulathon.dto.AdminSummaryDto;
import com.simulathon.dto.ParticipantLoginRequest;
import com.simulathon.dto.ParticipantLoginResponse;
import com.simulathon.dto.ParticipantSummaryDto;
import com.simulathon.entity.Admin;
import com.simulathon.entity.AdminRole;
import com.simulathon.entity.Participant;
import com.simulathon.entity.Team;
import com.simulathon.exception.InvalidCredentialsException;
import com.simulathon.repository.AdminRepository;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.TeamRepository;
import com.simulathon.security.JwtService;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Authenticates participants and admins against persisted credentials and issues signed JWTs.
 */
@Service
public class AuthService {

    private static final String TOKEN_TYPE_BEARER = "Bearer";
    private static final int BCRYPT_MAX_BYTES = 72;
    private static final String INVALID_PARTICIPANT_CREDENTIALS_MESSAGE =
            "Invalid team registration ID, email, or password";
    private static final String INVALID_ADMIN_CREDENTIALS_MESSAGE =
            "Invalid username or password";
    private static final String FALLBACK_DUMMY_BCRYPT_HASH =
            "$2a$12$R9h/cIPz0gi.URNNX3kh2OPST9/PgBkqquzi.Ss7KIUgO2t0jWMUW";

    private final TeamRepository teamRepository;
    private final ParticipantRepository participantRepository;
    private final AdminRepository adminRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final String dummyPasswordHash;

    public AuthService(
            TeamRepository teamRepository,
            ParticipantRepository participantRepository,
            AdminRepository adminRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService
    ) {
        this.teamRepository = teamRepository;
        this.participantRepository = participantRepository;
        this.adminRepository = adminRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        String encodedDummy = passwordEncoder.encode("simulathon-timing-guard-" + UUID.randomUUID());
        this.dummyPasswordHash = (encodedDummy == null || encodedDummy.isBlank())
                ? FALLBACK_DUMMY_BCRYPT_HASH
                : encodedDummy;
    }

    @Transactional(readOnly = true)
    public ParticipantLoginResponse loginParticipant(ParticipantLoginRequest request) {
        String normalizedTeamRegistrationId = request.teamRegistrationId().trim().toUpperCase(Locale.ROOT);
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);

        Optional<Team> teamOpt = teamRepository.findByTeamRegistrationId(normalizedTeamRegistrationId);
        Optional<Participant> participantOpt = participantRepository.findByEmailIgnoreCase(normalizedEmail);

        Team team = teamOpt.orElse(null);
        Participant participant = participantOpt.orElse(null);

        boolean participantInTeam = team != null
                && participant != null
                && participant.getTeam() != null
                && team.getId().equals(participant.getTeam().getId());

        // Always perform BCrypt work even when team/participant does not match to mitigate timing enumeration.
        String hashToVerify = participantInTeam ? participant.getPasswordHash() : dummyPasswordHash;
        boolean passwordValid = matchesPassword(request.password(), hashToVerify);

        if (!participantInTeam || !passwordValid) {
            throw new InvalidCredentialsException(INVALID_PARTICIPANT_CREDENTIALS_MESSAGE);
        }

        String token = jwtService.generateParticipantToken(participant, team);
        ParticipantSummaryDto summary = new ParticipantSummaryDto(
                participant.getId(),
                participant.getFullName(),
                participant.getEmail(),
                participant.getDepartment(),
                participant.getRole().name(),
                team.getId(),
                team.getTeamRegistrationId(),
                team.getTeamName(),
                team.getCollegeName()
        );

        return new ParticipantLoginResponse(
                token,
                TOKEN_TYPE_BEARER,
                jwtService.getExpirationMs(),
                summary
        );
    }

    @Transactional(readOnly = true)
    public AdminLoginResponse loginAdmin(AdminLoginRequest request) {
        String normalizedUsername = request.username().trim().toLowerCase(Locale.ROOT);

        Optional<Admin> adminOpt = adminRepository.findByUsernameIgnoreCase(normalizedUsername);
        Admin admin = adminOpt.orElse(null);

        // Always execute BCrypt verification work on missing or deactivated admins to mitigate timing enumeration.
        String hashToVerify = admin != null ? admin.getPasswordHash() : dummyPasswordHash;
        boolean passwordValid = matchesPassword(request.password(), hashToVerify);

        if (admin == null || !admin.isActive() || !passwordValid) {
            throw new InvalidCredentialsException(INVALID_ADMIN_CREDENTIALS_MESSAGE);
        }

        String token = jwtService.generateAdminToken(admin);
        AdminRole role = admin.getRole() != null ? admin.getRole() : AdminRole.ADMIN;
        AdminSummaryDto summary = new AdminSummaryDto(
                admin.getId(),
                admin.getUsername(),
                role.name()
        );

        return new AdminLoginResponse(
                token,
                TOKEN_TYPE_BEARER,
                jwtService.getExpirationMs(),
                summary
        );
    }

    private boolean matchesPassword(String rawPassword, String encodedPassword) {
        if (rawPassword == null || rawPassword.isBlank() || encodedPassword == null || encodedPassword.isBlank()) {
            return false;
        }
        // Reject inputs above BCrypt's 72-byte limit explicitly so passwords are never truncated.
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            return false;
        }
        return passwordEncoder.matches(rawPassword, encodedPassword);
    }
}
