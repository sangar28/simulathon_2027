package com.simulathon.service;

import com.simulathon.dto.ParticipantPhaseAccessDto;
import com.simulathon.dto.ParticipantPhaseOverviewDto;
import com.simulathon.entity.CompetitionPhase;
import com.simulathon.entity.Participant;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.PhaseStatus;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import com.simulathon.entity.TeamPhaseStatus;
import com.simulathon.exception.InvalidCredentialsException;
import com.simulathon.exception.QuizAccessDeniedException;
import com.simulathon.exception.ResourceNotFoundException;
import com.simulathon.repository.CompetitionPhaseRepository;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.TeamPhaseStatusRepository;
import com.simulathon.security.AuthenticatedUser;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Provides participant-scoped competition phase visibility and backend-enforced
 * Round 2 / Round 3 eligibility gating using recorded TeamPhaseStatus decisions.
 */
@Service
public class ParticipantPhaseService {

    public static final String DECISION_SHORTLISTED = "SHORTLISTED";
    public static final String DECISION_NOT_SHORTLISTED = "NOT_SHORTLISTED";
    public static final String DECISION_PENDING_REVIEW = "PENDING_REVIEW";

    private final CompetitionPhaseRepository phaseRepository;
    private final ParticipantRepository participantRepository;
    private final TeamPhaseStatusRepository teamPhaseStatusRepository;
    private final TeamScoringAndShortlistService teamScoringAndShortlistService;
    private final Clock utcClock;

    public ParticipantPhaseService(
        CompetitionPhaseRepository phaseRepository,
        ParticipantRepository participantRepository,
        TeamPhaseStatusRepository teamPhaseStatusRepository,
        TeamScoringAndShortlistService teamScoringAndShortlistService,
        Clock utcClock
    ) {
        this.phaseRepository = phaseRepository;
        this.participantRepository = participantRepository;
        this.teamPhaseStatusRepository = teamPhaseStatusRepository;
        this.teamScoringAndShortlistService = teamScoringAndShortlistService;
        this.utcClock = utcClock;
    }

    @Transactional(readOnly = true)
    public List<ParticipantPhaseOverviewDto> listParticipantPhases(AuthenticatedUser user) {
        Participant participant = resolveParticipant(user);
        UUID teamId = participant.getTeam().getId();
        OffsetDateTime serverNow = OffsetDateTime.now(utcClock);

        Map<PhaseCode, TeamPhaseStatus> statusByPhase = teamPhaseStatusRepository
            .findByTeamIdOrderByPhaseDisplayOrderAsc(teamId)
            .stream()
            .collect(Collectors.toMap(tps -> tps.getPhase().getPhaseCode(), tps -> tps, (a, b) -> a));

        TeamPhaseStatus round1Record = statusByPhase.get(PhaseCode.ROUND_1);
        TeamPhaseStatus round2Record = statusByPhase.get(PhaseCode.ROUND_2);
        boolean round2TeamEligible = teamScoringAndShortlistService.isTeamEligibleForRound2(round1Record, round2Record);
        String round1ShortlistDecision = resolveEffectiveRound1Decision(round1Record, round2TeamEligible);

        return phaseRepository.findAllByOrderByDisplayOrderAsc().stream()
            .filter(phase -> phase.isEnabled() && phase.getStatus() != PhaseStatus.DRAFT)
            .map(phase -> toOverviewDto(
                phase,
                statusByPhase.get(phase.getPhaseCode()),
                round1ShortlistDecision,
                round2TeamEligible,
                serverNow
            ))
            .toList();
    }

    /**
     * Returns the authoritative Round 1 -> Round 2 shortlist status for the authenticated team
     * regardless of whether ROUND_1 or ROUND_2 phases are currently DRAFT or disabled.
     */
    @Transactional(readOnly = true)
    public com.simulathon.dto.ParticipantShortlistStatusDto getShortlistStatus(AuthenticatedUser user) {
        Participant participant = resolveParticipant(user);
        com.simulathon.entity.Team team = participant.getTeam();
        UUID teamId = team.getId();

        Map<PhaseCode, TeamPhaseStatus> statusByPhase = teamPhaseStatusRepository
            .findByTeamIdOrderByPhaseDisplayOrderAsc(teamId)
            .stream()
            .collect(Collectors.toMap(tps -> tps.getPhase().getPhaseCode(), tps -> tps, (a, b) -> a));

        TeamPhaseStatus round1Record = statusByPhase.get(PhaseCode.ROUND_1);
        TeamPhaseStatus round2Record = statusByPhase.get(PhaseCode.ROUND_2);
        TeamPhaseStatus round3Record = statusByPhase.get(PhaseCode.ROUND_3);

        boolean round2Eligible = teamScoringAndShortlistService.isTeamEligibleForRound2(round1Record, round2Record);
        String shortlistDecision = resolveEffectiveRound1Decision(round1Record, round2Eligible);

        boolean round2PhasePublished = phaseRepository.findByPhaseCode(PhaseCode.ROUND_2)
            .filter(p -> p.isEnabled() && p.getStatus() != PhaseStatus.DRAFT)
            .isPresent();
        boolean round2Unlocked = round2Eligible && round2PhasePublished;

        TeamPhaseEligibilityStatus r1Status = round1Record != null
            ? round1Record.getEligibilityStatus()
            : TeamPhaseEligibilityStatus.ELIGIBLE;
        TeamPhaseEligibilityStatus r2Status = round2Record != null
            ? round2Record.getEligibilityStatus()
            : (round2Eligible ? TeamPhaseEligibilityStatus.ELIGIBLE : TeamPhaseEligibilityStatus.NOT_ELIGIBLE);
        TeamPhaseEligibilityStatus r3Status = round3Record != null
            ? round3Record.getEligibilityStatus()
            : TeamPhaseEligibilityStatus.NOT_ELIGIBLE;

        OffsetDateTime decidedAt = null;
        if (round1Record != null && round1Record.getDecidedAt() != null) {
            decidedAt = round1Record.getDecidedAt();
        } else if (round2Record != null && round2Record.getDecidedAt() != null) {
            decidedAt = round2Record.getDecidedAt();
        }

        boolean isTeamLeader = participant.getRole() == com.simulathon.entity.ParticipantRole.LEADER;

        return new com.simulathon.dto.ParticipantShortlistStatusDto(
            team.getTeamRegistrationId(),
            team.getTeamName(),
            isTeamLeader,
            shortlistDecision,
            r1Status,
            r2Status,
            r3Status,
            round2Eligible,
            round2PhasePublished,
            round2Unlocked,
            decidedAt
        );
    }

    private String resolveEffectiveRound1Decision(TeamPhaseStatus round1Record, boolean round2TeamEligible) {
        if (round2TeamEligible) {
            return DECISION_SHORTLISTED;
        }
        return resolveRound1Decision(round1Record);
    }

    @Transactional(readOnly = true)
    public ParticipantPhaseAccessDto getAuthorizedPhaseAccess(PhaseCode phaseCode, AuthenticatedUser user) {
        Participant participant = resolveParticipant(user);
        UUID teamId = participant.getTeam().getId();
        OffsetDateTime serverNow = OffsetDateTime.now(utcClock);

        CompetitionPhase phase = phaseRepository.findByPhaseCode(phaseCode)
            .filter(p -> p.isEnabled() && p.getStatus() != PhaseStatus.DRAFT)
            .orElseThrow(() -> new ResourceNotFoundException("Competition phase is not currently available"));

        boolean eligible = teamScoringAndShortlistService.isParticipantEligibleForPhase(participant.getId(), phaseCode);
        if (!eligible) {
            throw new QuizAccessDeniedException("Your team is not shortlisted or eligible for " + phase.getTitle());
        }

        TeamPhaseStatus ownStatus = teamPhaseStatusRepository.findByTeamIdAndPhasePhaseCode(teamId, phaseCode)
            .orElse(null);
        TeamPhaseStatus round1Status = phaseCode == PhaseCode.ROUND_1
            ? ownStatus
            : teamPhaseStatusRepository.findByTeamIdAndPhasePhaseCode(teamId, PhaseCode.ROUND_1).orElse(null);

        TeamPhaseEligibilityStatus effectiveEligibility = ownStatus != null
            ? ownStatus.getEligibilityStatus()
            : (phaseCode == PhaseCode.ROUND_1 ? TeamPhaseEligibilityStatus.ELIGIBLE : TeamPhaseEligibilityStatus.NOT_ELIGIBLE);

        String shortlistDecision = resolveRound1Decision(round1Status);

        return new ParticipantPhaseAccessDto(
            phase.getPhaseCode(),
            phase.getTitle(),
            phase.getDescription(),
            phase.getInstructions(),
            phase.getTimezone(),
            phase.getStartAt(),
            phase.getEndAt(),
            phase.getStatus(),
            effectiveEligibility,
            shortlistDecision,
            round1Status != null ? round1Status.getDecidedAt() : null,
            phase.getProblemStatementTitle(),
            phase.getProblemStatementContent(),
            phase.getProblemStatementPublishedAt(),
            phase.getSubmissionOpenAt(),
            phase.getSubmissionDeadlineAt(),
            phase.getEventDate(),
            phase.getReportingTime(),
            phase.getEventStartTime(),
            phase.getEventEndTime(),
            phase.getVenue(),
            serverNow
        );
    }

    private ParticipantPhaseOverviewDto toOverviewDto(
        CompetitionPhase phase,
        TeamPhaseStatus teamPhaseStatus,
        String round1ShortlistDecision,
        boolean round2TeamEligible,
        OffsetDateTime serverNow
    ) {
        TeamPhaseEligibilityStatus effectiveEligibility = teamPhaseStatus != null
            ? teamPhaseStatus.getEligibilityStatus()
            : (phase.getPhaseCode() == PhaseCode.ROUND_1
                ? TeamPhaseEligibilityStatus.ELIGIBLE
                : TeamPhaseEligibilityStatus.NOT_ELIGIBLE);

        String decisionForCard = switch (phase.getPhaseCode()) {
            case ROUND_1 -> round1ShortlistDecision;
            case ROUND_2 -> round2TeamEligible ? DECISION_SHORTLISTED : round1ShortlistDecision;
            case ROUND_3 -> effectiveEligibility.canParticipateInPhase()
                ? DECISION_SHORTLISTED
                : (effectiveEligibility == TeamPhaseEligibilityStatus.REJECTED
                    ? DECISION_NOT_SHORTLISTED
                    : DECISION_PENDING_REVIEW);
        };

        boolean round2Unlocked = phase.getPhaseCode() == PhaseCode.ROUND_2 && round2TeamEligible;

        return new ParticipantPhaseOverviewDto(
            phase.getPhaseCode(),
            phase.getDisplayOrder(),
            phase.getTitle(),
            phase.getDescription(),
            phase.getPhaseCode() == PhaseCode.ROUND_2 && !round2Unlocked ? null : phase.getInstructions(),
            phase.getTimezone(),
            phase.getStartAt(),
            phase.getEndAt(),
            phase.getStatus(),
            phase.isEnabled(),
            effectiveEligibility,
            decisionForCard,
            teamPhaseStatus != null && teamPhaseStatus.isShortlistedForNextRound(),
            teamPhaseStatus != null ? teamPhaseStatus.getDecidedAt() : null,
            round2Unlocked,
            phase.getSubmissionOpenAt(),
            phase.getSubmissionDeadlineAt(),
            phase.getEventDate(),
            phase.getReportingTime(),
            phase.getEventStartTime(),
            phase.getEventEndTime(),
            phase.getVenue(),
            serverNow
        );
    }

    private String resolveRound1Decision(TeamPhaseStatus round1Status) {
        if (round1Status == null) {
            return DECISION_PENDING_REVIEW;
        }
        if (round1Status.getEligibilityStatus() == TeamPhaseEligibilityStatus.SHORTLISTED
            || round1Status.isShortlistedForNextRound()) {
            return DECISION_SHORTLISTED;
        }
        if (round1Status.getEligibilityStatus() == TeamPhaseEligibilityStatus.REJECTED
            || round1Status.getEligibilityStatus() == TeamPhaseEligibilityStatus.NOT_ELIGIBLE) {
            return DECISION_NOT_SHORTLISTED;
        }
        return DECISION_PENDING_REVIEW;
    }

    private Participant resolveParticipant(AuthenticatedUser user) {
        if (user == null || user.id() == null || !"PARTICIPANT".equals(user.accountType())) {
            throw new InvalidCredentialsException("Participant authentication required");
        }
        return participantRepository.findById(user.id())
            .orElseThrow(() -> new InvalidCredentialsException("Authenticated participant account not found"));
    }
}
