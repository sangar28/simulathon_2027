package com.simulathon.service;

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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TeamRegistrationService {

    private static final Logger log = LoggerFactory.getLogger(TeamRegistrationService.class);
    private static final int MIN_ADDITIONAL_MEMBERS = 2;
    private static final int MAX_ADDITIONAL_MEMBERS = 3;
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_PASSWORD_LENGTH = 72;
    private static final Pattern NORMALIZED_PHONE_PATTERN = Pattern.compile("^\\+?[0-9]{10,15}$");

    private final TeamRepository teamRepository;
    private final ParticipantRepository participantRepository;
    private final CollegeEligibilityValidator collegeEligibilityValidator;
    private final TeamRegistrationIdGenerator teamRegistrationIdGenerator;
    private final PasswordEncoder passwordEncoder;

    public TeamRegistrationService(
        TeamRepository teamRepository,
        ParticipantRepository participantRepository,
        CollegeEligibilityValidator collegeEligibilityValidator,
        TeamRegistrationIdGenerator teamRegistrationIdGenerator,
        PasswordEncoder passwordEncoder
    ) {
        this.teamRepository = teamRepository;
        this.participantRepository = participantRepository;
        this.collegeEligibilityValidator = collegeEligibilityValidator;
        this.teamRegistrationIdGenerator = teamRegistrationIdGenerator;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public TeamRegistrationResponse registerTeam(TeamRegistrationRequest request) {
        if (request == null || request.leader() == null || request.members() == null) {
            throw new InvalidRegistrationException("Team registration details are required");
        }

        String teamName = normalizeRequiredText(request.teamName(), "Team name", 2, 150);
        String collegeName = normalizeRequiredText(request.collegeName(), "College name", 2, 255);

        List<ParticipantRegistrationRequest> members = request.members();
        if (members.size() < MIN_ADDITIONAL_MEMBERS || members.size() > MAX_ADDITIONAL_MEMBERS) {
            throw new InvalidRegistrationException(
                "A team must have 1 leader and 2 or 3 additional members (3 to 4 participants total)"
            );
        }

        List<NormalizedParticipant> normalizedParticipants = new ArrayList<>(1 + members.size());
        normalizedParticipants.add(normalizeParticipant(request.leader(), ParticipantRole.LEADER));
        for (ParticipantRegistrationRequest member : members) {
            if (member == null) {
                throw new InvalidRegistrationException("Member details must not be null");
            }
            normalizedParticipants.add(normalizeParticipant(member, ParticipantRole.MEMBER));
        }

        List<String> normalizedEmails = normalizedParticipants.stream()
            .map(NormalizedParticipant::email)
            .toList();

        collegeEligibilityValidator.validateCollegeEligibility(collegeName, normalizedEmails);

        ensureNoDuplicateEmailsInRequest(normalizedEmails);

        if (teamRepository.existsByTeamNameIgnoreCase(teamName)) {
            throw new DuplicateResourceException("A team with this team name is already registered");
        }

        for (String email : normalizedEmails) {
            if (participantRepository.existsByEmailIgnoreCase(email)) {
                throw new DuplicateResourceException(
                    "A participant with email '" + email + "' is already registered"
                );
            }
        }

        String teamRegistrationId = teamRegistrationIdGenerator.nextTeamRegistrationId();

        Team team = new Team();
        team.setTeamRegistrationId(teamRegistrationId);
        team.setTeamName(teamName);
        team.setCollegeName(collegeName);

        Team savedTeam = teamRepository.save(team);

        List<Participant> entitiesToSave = new ArrayList<>(normalizedParticipants.size());
        for (NormalizedParticipant item : normalizedParticipants) {
            Participant participant = new Participant();
            participant.setTeam(savedTeam);
            participant.setFullName(item.fullName());
            participant.setEmail(item.email());
            participant.setPhone(item.phone());
            participant.setDepartment(item.department());
            participant.setPasswordHash(passwordEncoder.encode(item.rawPassword()));
            participant.setRole(item.role());
            entitiesToSave.add(participant);
        }

        participantRepository.saveAll(entitiesToSave);

        log.info(
            "Registered team {} with {} participants",
            teamRegistrationId,
            entitiesToSave.size()
        );

        return new TeamRegistrationResponse(
            savedTeam.getTeamRegistrationId(),
            savedTeam.getTeamName(),
            "Team registered successfully",
            entitiesToSave.size()
        );
    }

    private NormalizedParticipant normalizeParticipant(
        ParticipantRegistrationRequest dto,
        ParticipantRole role
    ) {
        String fullName = normalizeRequiredText(dto.fullName(), "Full name", 2, 150);
        String email = normalizeEmail(dto.email());
        String phone = normalizePhone(dto.phone());
        String department = normalizeRequiredText(dto.department(), "Department", 2, 120);
        String password = validatePassword(dto.password());
        return new NormalizedParticipant(fullName, email, phone, department, password, role);
    }

    private void ensureNoDuplicateEmailsInRequest(List<String> normalizedEmails) {
        Set<String> seen = new HashSet<>();
        for (String email : normalizedEmails) {
            if (!seen.add(email)) {
                throw new DuplicateResourceException(
                    "Duplicate email '" + email + "' found within the team registration"
                );
            }
        }
    }

    private String normalizeRequiredText(String value, String fieldLabel, int minLen, int maxLen) {
        if (value == null) {
            throw new InvalidRegistrationException(fieldLabel + " is required");
        }
        String trimmed = value.trim().replaceAll("\\s+", " ");
        if (trimmed.length() < minLen || trimmed.length() > maxLen) {
            throw new InvalidRegistrationException(
                fieldLabel + " must be between " + minLen + " and " + maxLen + " characters"
            );
        }
        return trimmed;
    }

    private String normalizeEmail(String rawEmail) {
        if (rawEmail == null || rawEmail.isBlank()) {
            throw new InvalidRegistrationException("Email is required");
        }
        String normalized = rawEmail.trim().toLowerCase(Locale.ROOT);
        if (normalized.length() > 255) {
            throw new InvalidRegistrationException("Email must not exceed 255 characters");
        }
        return normalized;
    }

    private String normalizePhone(String rawPhone) {
        if (rawPhone == null || rawPhone.isBlank()) {
            throw new InvalidRegistrationException("Phone number is required");
        }
        String compact = rawPhone.trim().replaceAll("[\\s-]+", "");
        if (!NORMALIZED_PHONE_PATTERN.matcher(compact).matches() || compact.length() > 20) {
            throw new InvalidRegistrationException(
                "Phone number must contain 10 to 15 digits (optional leading +)"
            );
        }
        return compact;
    }

    private String validatePassword(String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new InvalidRegistrationException("Password is required");
        }
        if (rawPassword.length() < MIN_PASSWORD_LENGTH) {
            throw new InvalidRegistrationException(
                "Password must be at least " + MIN_PASSWORD_LENGTH + " characters"
            );
        }
        int utf8ByteLength = rawPassword.getBytes(StandardCharsets.UTF_8).length;
        if (utf8ByteLength > MAX_PASSWORD_LENGTH) {
            throw new InvalidRegistrationException(
                "Password must not exceed " + MAX_PASSWORD_LENGTH + " UTF-8 bytes"
            );
        }
        return rawPassword;
    }

    private record NormalizedParticipant(
        String fullName,
        String email,
        String phone,
        String department,
        String rawPassword,
        ParticipantRole role
    ) {
    }
}
