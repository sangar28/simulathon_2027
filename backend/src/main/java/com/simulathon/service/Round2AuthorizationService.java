package com.simulathon.service;

import com.simulathon.entity.CompetitionPhase;
import com.simulathon.entity.Participant;
import com.simulathon.entity.ParticipantRole;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.PhaseStatus;
import com.simulathon.entity.PhaseSubmissionPolicy;
import com.simulathon.entity.Team;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import com.simulathon.entity.TeamPhaseStatus;
import com.simulathon.exception.InvalidCredentialsException;
import com.simulathon.exception.QuizAccessDeniedException;
import com.simulathon.exception.QuizDomainException;
import com.simulathon.exception.ResourceNotFoundException;
import com.simulathon.repository.CompetitionPhaseRepository;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.TeamPhaseStatusRepository;
import com.simulathon.security.AuthenticatedUser;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Enforces Round 2 participant eligibility (Round 1 shortlist), team ownership,
 * registered team leader authorization for write operations, and server-authoritative submission windows.
 */
@Service
public class Round2AuthorizationService {

    private final ParticipantRepository participantRepository;
    private final CompetitionPhaseRepository phaseRepository;
    private final TeamPhaseStatusRepository teamPhaseStatusRepository;
    private final TeamScoringAndShortlistService teamScoringAndShortlistService;
    private final Round2PolicyService round2PolicyService;
    private final Clock utcClock;

    public Round2AuthorizationService(
        ParticipantRepository participantRepository,
        CompetitionPhaseRepository phaseRepository,
        TeamPhaseStatusRepository teamPhaseStatusRepository,
        TeamScoringAndShortlistService teamScoringAndShortlistService,
        Round2PolicyService round2PolicyService,
        Clock utcClock
    ) {
        this.participantRepository = participantRepository;
        this.phaseRepository = phaseRepository;
        this.teamPhaseStatusRepository = teamPhaseStatusRepository;
        this.teamScoringAndShortlistService = teamScoringAndShortlistService;
        this.round2PolicyService = round2PolicyService;
        this.utcClock = utcClock;
    }

    @Transactional(readOnly = true)
    public AuthorizedRound2Context authorizeParticipantRead(AuthenticatedUser user) {
        Participant participant = resolveAuthenticatedParticipant(user);
        Team team = participant.getTeam();
        // Force initialization of lazy Team proxy while inside active transaction
        team.getTeamRegistrationId();

        CompetitionPhase round2Phase = phaseRepository.findByPhaseCode(PhaseCode.ROUND_2)
            .filter(p -> p.isEnabled() && p.getStatus() != PhaseStatus.DRAFT)
            .orElseThrow(() -> new ResourceNotFoundException("Round 2 is not open or published yet"));

        boolean eligible = teamScoringAndShortlistService.isParticipantEligibleForPhase(
            participant.getId(),
            PhaseCode.ROUND_2
        );
        if (!eligible) {
            throw new QuizAccessDeniedException(
                "Only teams manually shortlisted from Round 1 can access Round 2 submissions"
            );
        }

        List<Participant> roster = participantRepository.findByTeamIdOrderByRoleAscFullNameAsc(team.getId());
        Participant leader = roster.stream()
            .filter(m -> m.getRole() == ParticipantRole.LEADER)
            .findFirst()
            .orElse(null);

        boolean isTeamLeader = leader != null
            && leader.getId().equals(participant.getId())
            && participant.getRole() == ParticipantRole.LEADER;

        TeamPhaseStatus round1Status = teamPhaseStatusRepository
            .findByTeamIdAndPhasePhaseCode(team.getId(), PhaseCode.ROUND_1)
            .orElse(null);
        TeamPhaseStatus round2Status = teamPhaseStatusRepository
            .findByTeamIdAndPhaseId(team.getId(), round2Phase.getId())
            .orElse(null);
        TeamPhaseStatus round3Status = teamPhaseStatusRepository
            .findByTeamIdAndPhasePhaseCode(team.getId(), PhaseCode.ROUND_3)
            .orElse(null);

        PhaseSubmissionPolicy policy = round2PolicyService.getPolicyOrThrow(round2Phase);
        OffsetDateTime serverNow = OffsetDateTime.now(utcClock);

        return new AuthorizedRound2Context(
            participant,
            team,
            leader,
            isTeamLeader,
            round2Phase,
            policy,
            round1Status,
            round2Status,
            round3Status,
            serverNow
        );
    }

    @Transactional
    public AuthorizedRound2Context authorizeTeamLeaderWrite(
        AuthenticatedUser user,
        boolean requireUploadsEnabled,
        boolean requireOpenSubmissionWindow
    ) {
        AuthorizedRound2Context ctx = authorizeParticipantRead(user);
        if (!ctx.isTeamLeader()) {
            throw new QuizAccessDeniedException(
                "Only the registered team leader can upload, modify, or finalize the Round 2 submission"
            );
        }
        if (ctx.round2Eligibility() == TeamPhaseEligibilityStatus.REJECTED
            || ctx.round2Eligibility() == TeamPhaseEligibilityStatus.SHORTLISTED) {
            throw new QuizAccessDeniedException(
                "Round 2 review has been completed and your submission is now read-only"
            );
        }
        if (requireOpenSubmissionWindow) {
            assertSubmissionWindowOpen(ctx.round2Phase(), ctx.serverNow());
        }
        if (requireUploadsEnabled && !ctx.policy().isUploadsEnabled()) {
            throw new QuizDomainException("Round 2 file uploads are currently disabled by the organizing committee");
        }
        return ctx;
    }

    /**
     * Enforces the intersection of the configured phase schedule ({@code startAt}..{@code endAt})
     * and the Round 2 submission window ({@code submissionOpenAt}..{@code submissionDeadlineAt}).
     */
    public String resolveWindowLockReason(CompetitionPhase round2Phase, OffsetDateTime serverNow) {
        if (!round2Phase.isEnabled()) {
            return "Round 2 is currently disabled.";
        }
        if (round2Phase.getStatus() == PhaseStatus.DRAFT || round2Phase.getStatus() == PhaseStatus.SCHEDULED) {
            return "Round 2 submissions have not opened yet.";
        }
        if (round2Phase.getStatus() == PhaseStatus.CLOSED) {
            return "Round 2 submissions are closed.";
        }
        if (round2Phase.getStartAt() != null && serverNow.isBefore(round2Phase.getStartAt())) {
            return "Round 2 phase has not started yet.";
        }
        if (round2Phase.getSubmissionOpenAt() != null && serverNow.isBefore(round2Phase.getSubmissionOpenAt())) {
            return "Submission window has not opened yet.";
        }
        if (round2Phase.getSubmissionDeadlineAt() != null && !serverNow.isBefore(round2Phase.getSubmissionDeadlineAt())) {
            return "Round 2 submission deadline has passed.";
        }
        if (round2Phase.getEndAt() != null && !serverNow.isBefore(round2Phase.getEndAt())) {
            return "Round 2 phase window has ended.";
        }
        return null;
    }

    public void assertSubmissionWindowOpen(CompetitionPhase round2Phase, OffsetDateTime serverNow) {
        String lockReason = resolveWindowLockReason(round2Phase, serverNow);
        if (lockReason != null) {
            throw new QuizDomainException(lockReason);
        }
    }

    private Participant resolveAuthenticatedParticipant(AuthenticatedUser user) {
        if (user == null || user.id() == null || !"PARTICIPANT".equals(user.accountType())) {
            throw new InvalidCredentialsException("Participant authentication required");
        }
        return participantRepository.findById(user.id())
            .orElseThrow(() -> new InvalidCredentialsException("Authenticated participant account not found"));
    }

    public record AuthorizedRound2Context(
        Participant participant,
        Team team,
        Participant leader,
        boolean isTeamLeader,
        CompetitionPhase round2Phase,
        PhaseSubmissionPolicy policy,
        TeamPhaseStatus round1Status,
        TeamPhaseStatus round2Status,
        TeamPhaseStatus round3Status,
        OffsetDateTime serverNow
    ) {
        public TeamPhaseEligibilityStatus round2Eligibility() {
            return round2Status != null
                ? round2Status.getEligibilityStatus()
                : TeamPhaseEligibilityStatus.NOT_ELIGIBLE;
        }
    }
}
