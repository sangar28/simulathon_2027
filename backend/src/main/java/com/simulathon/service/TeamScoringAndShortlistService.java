package com.simulathon.service;

import com.simulathon.dto.ParticipantQuizResultDto;
import com.simulathon.entity.Admin;
import com.simulathon.entity.CompetitionPhase;
import com.simulathon.entity.Participant;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.PhaseShortlistDecision;
import com.simulathon.entity.Quiz;
import com.simulathon.entity.QuizAttempt;
import com.simulathon.entity.QuizAttemptStatus;
import com.simulathon.entity.ShortlistDecisionType;
import com.simulathon.entity.Team;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import com.simulathon.entity.TeamPhaseStatus;
import com.simulathon.entity.TeamQuizResult;
import com.simulathon.exception.QuizDomainException;
import com.simulathon.exception.ResourceNotFoundException;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.PhaseShortlistDecisionRepository;
import com.simulathon.repository.QuizAttemptRepository;
import com.simulathon.repository.TeamPhaseStatusRepository;
import com.simulathon.repository.TeamQuizResultRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Calculates Round 1 team quiz averages (with absent members counted as zero in the denominator
 * of total registered team members) and enforces admin manual shortlisting with team-level eligibility.
 */
@Service
public class TeamScoringAndShortlistService {

    private final ParticipantRepository participantRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final TeamQuizResultRepository teamQuizResultRepository;
    private final TeamPhaseStatusRepository teamPhaseStatusRepository;
    private final PhaseShortlistDecisionRepository phaseShortlistDecisionRepository;
    private final Clock utcClock;

    public TeamScoringAndShortlistService(
        ParticipantRepository participantRepository,
        QuizAttemptRepository quizAttemptRepository,
        TeamQuizResultRepository teamQuizResultRepository,
        TeamPhaseStatusRepository teamPhaseStatusRepository,
        PhaseShortlistDecisionRepository phaseShortlistDecisionRepository,
        Clock utcClock
    ) {
        this.participantRepository = participantRepository;
        this.quizAttemptRepository = quizAttemptRepository;
        this.teamQuizResultRepository = teamQuizResultRepository;
        this.teamPhaseStatusRepository = teamPhaseStatusRepository;
        this.phaseShortlistDecisionRepository = phaseShortlistDecisionRepository;
        this.utcClock = utcClock;
    }

    /**
     * Calculates and persists aggregate Round 1 scoring for a team.
     * Qualifying threshold is recorded for reference only and never auto-shortlists a team.
     */
    @Transactional
    public TeamQuizResult recalculateTeamQuizResult(Quiz quiz, Team team) {
        if (quiz == null || team == null) {
            throw new QuizDomainException("Quiz and team are required for score calculation");
        }
        List<Participant> registeredMembers = participantRepository.findByTeamId(team.getId());
        if (registeredMembers.isEmpty()) {
            throw new QuizDomainException("Team has no registered members");
        }

        List<QuizAttempt> attempts = quizAttemptRepository.findByQuizIdAndTeamIdOrderByStartedAtAsc(
            quiz.getId(),
            team.getId()
        );

        Set<UUID> attemptedMemberIds = new HashSet<>();
        Map<UUID, BigDecimal> memberBestCompletedScores = new HashMap<>();

        for (QuizAttempt attempt : attempts) {
            UUID participantId = attempt.getParticipant().getId();
            attemptedMemberIds.add(participantId);
            if (attempt.getStatus().isCompleted()) {
                BigDecimal candidateScore = attempt.getScore() != null ? attempt.getScore() : BigDecimal.ZERO;
                memberBestCompletedScores.merge(
                    participantId,
                    candidateScore,
                    (existing, incoming) -> existing.compareTo(incoming) >= 0 ? existing : incoming
                );
            }
        }

        int totalRegistered = registeredMembers.size();
        int completedMembers = memberBestCompletedScores.size();
        int absentMembers = totalRegistered - completedMembers;

        BigDecimal totalScoreSum = memberBestCompletedScores.values().stream()
            .reduce(BigDecimal.ZERO, BigDecimal::add)
            .setScale(2, RoundingMode.HALF_UP);

        BigDecimal teamAverage = totalScoreSum.divide(
            BigDecimal.valueOf(totalRegistered),
            2,
            RoundingMode.HALF_UP
        );

        BigDecimal qualifyingMark = quiz.getQualifyingMark() != null ? quiz.getQualifyingMark() : BigDecimal.ZERO;
        boolean meetsQualifying = teamAverage.compareTo(qualifyingMark) >= 0;
        OffsetDateTime now = OffsetDateTime.now(utcClock);

        TeamQuizResult result = teamQuizResultRepository.findByQuizIdAndTeamId(quiz.getId(), team.getId())
            .orElseGet(TeamQuizResult::new);
        result.setQuiz(quiz);
        result.setTeam(team);
        result.setTotalRegisteredMembers(totalRegistered);
        result.setAttemptedMembersCount(attemptedMemberIds.size());
        result.setCompletedAttemptsCount(completedMembers);
        result.setAbsentMembersCount(absentMembers);
        result.setTotalScoreSum(totalScoreSum);
        result.setTeamAverageScore(teamAverage);
        result.setQualifyingMarkSnapshot(qualifyingMark);
        result.setMeetsQualifyingMark(meetsQualifying);
        result.setCalculatedAt(now);

        return teamQuizResultRepository.save(result);
    }

    /**
     * Recalculates all affected TeamQuizResult rows for a quiz (e.g. after qualifying mark changes).
     * Never modifies historical QuizAttempt scores or TeamPhaseStatus shortlisting decisions.
     */
    @Transactional
    public int recalculateResultsForQuiz(Quiz quiz) {
        if (quiz == null || quiz.getId() == null) {
            throw new QuizDomainException("Quiz is required for recalculation");
        }
        Map<UUID, Team> affectedTeams = new HashMap<>();
        for (TeamQuizResult existing : teamQuizResultRepository.findAllByQuizIdForUpdate(quiz.getId())) {
            Team team = existing.getTeam();
            if (team != null && team.getId() != null) {
                affectedTeams.put(team.getId(), team);
            }
        }
        for (Team teamWithAttempt : quizAttemptRepository.findDistinctTeamsByQuizId(quiz.getId())) {
            if (teamWithAttempt != null && teamWithAttempt.getId() != null) {
                affectedTeams.putIfAbsent(teamWithAttempt.getId(), teamWithAttempt);
            }
        }
        for (Team team : affectedTeams.values()) {
            recalculateTeamQuizResult(quiz, team);
        }
        return affectedTeams.size();
    }

    /**
     * Applies an explicit admin shortlisting or rejection decision for a team.
     * Shortlisting is entirely manual and independent of whether the team met the qualifying mark.
     */
    @Transactional
    public TeamPhaseStatus applyManualShortlistDecision(
        Team team,
        CompetitionPhase sourcePhase,
        CompetitionPhase targetPhase,
        boolean shortlist,
        Admin admin,
        BigDecimal referenceScore,
        BigDecimal qualifyingThresholdSnapshot,
        String remarks
    ) {
        if (team == null || sourcePhase == null || admin == null) {
            throw new QuizDomainException("Team, source phase, and admin are required for shortlisting");
        }
        if (targetPhase != null && sourcePhase.getId() != null && sourcePhase.getId().equals(targetPhase.getId())) {
            throw new QuizDomainException("Target phase must be distinct from source phase");
        }

        OffsetDateTime now = OffsetDateTime.now(utcClock);
        TeamPhaseStatus sourceStatus = teamPhaseStatusRepository.findByTeamIdAndPhaseId(team.getId(), sourcePhase.getId())
            .orElseGet(() -> {
                TeamPhaseStatus created = new TeamPhaseStatus();
                created.setTeam(team);
                created.setPhase(sourcePhase);
                created.setEligibilityStatus(TeamPhaseEligibilityStatus.ELIGIBLE);
                return created;
            });

        TeamPhaseEligibilityStatus previousStatus = sourceStatus.getEligibilityStatus();
        TeamPhaseEligibilityStatus newStatus = shortlist
            ? TeamPhaseEligibilityStatus.SHORTLISTED
            : TeamPhaseEligibilityStatus.REJECTED;

        sourceStatus.setEligibilityStatus(newStatus);
        sourceStatus.setShortlistedForNextRound(shortlist);
        sourceStatus.setEvaluationScore(referenceScore);
        sourceStatus.setDecidedByAdmin(admin);
        sourceStatus.setDecidedAt(now);
        sourceStatus.setAdminRemarks(remarks);

        TeamPhaseStatus savedSourceStatus = teamPhaseStatusRepository.save(sourceStatus);

        if (targetPhase != null) {
            TeamPhaseStatus targetStatus = teamPhaseStatusRepository.findByTeamIdAndPhaseId(team.getId(), targetPhase.getId())
                .orElseGet(() -> {
                    TeamPhaseStatus created = new TeamPhaseStatus();
                    created.setTeam(team);
                    created.setPhase(targetPhase);
                    return created;
                });
            targetStatus.setEligibilityStatus(
                shortlist ? TeamPhaseEligibilityStatus.ELIGIBLE : TeamPhaseEligibilityStatus.NOT_ELIGIBLE
            );
            targetStatus.setShortlistedForNextRound(false);
            targetStatus.setDecidedByAdmin(admin);
            targetStatus.setDecidedAt(now);
            targetStatus.setAdminRemarks(remarks);
            teamPhaseStatusRepository.save(targetStatus);
        }

        PhaseShortlistDecision decisionRecord = new PhaseShortlistDecision();
        decisionRecord.setTeamPhaseStatus(savedSourceStatus);
        decisionRecord.setTeam(team);
        decisionRecord.setSourcePhase(sourcePhase);
        decisionRecord.setTargetPhase(targetPhase);
        decisionRecord.setDecision(shortlist ? ShortlistDecisionType.SHORTLISTED : ShortlistDecisionType.REJECTED);
        decisionRecord.setPreviousStatus(previousStatus);
        decisionRecord.setNewStatus(newStatus);
        decisionRecord.setReferenceScore(referenceScore);
        decisionRecord.setQualifyingThresholdSnapshot(qualifyingThresholdSnapshot);
        decisionRecord.setRemarks(remarks);
        decisionRecord.setDecidedByAdmin(admin);
        decisionRecord.setDecidedAt(now);
        phaseShortlistDecisionRepository.save(decisionRecord);

        return savedSourceStatus;
    }

    /**
     * Checks team-level phase eligibility for any registered participant in that team.
     */
    @Transactional(readOnly = true)
    public boolean isParticipantEligibleForPhase(UUID participantId, PhaseCode phaseCode) {
        Participant participant = participantRepository.findById(participantId)
            .orElseThrow(() -> new ResourceNotFoundException("Participant not found"));
        UUID teamId = participant.getTeam().getId();

        Optional<TeamPhaseStatus> phaseStatus = teamPhaseStatusRepository.findByTeamIdAndPhasePhaseCode(teamId, phaseCode);
        if (phaseCode == PhaseCode.ROUND_1 && phaseStatus.isEmpty()) {
            return true;
        }
        if (phaseCode == PhaseCode.ROUND_2) {
            Optional<TeamPhaseStatus> round1Status = teamPhaseStatusRepository.findByTeamIdAndPhasePhaseCode(teamId, PhaseCode.ROUND_1);
            return isTeamEligibleForRound2(round1Status.orElse(null), phaseStatus.orElse(null));
        }
        return phaseStatus.map(status -> status.getEligibilityStatus().canParticipateInPhase()).orElse(false);
    }

    /**
     * Round 2 eligibility depends on the Round 1 shortlist decision rather than downstream
     * Round 3 shortlisting outcomes; a Round 3 rejection preserves read-only Round 2 access.
     */
    public boolean isTeamEligibleForRound2(TeamPhaseStatus round1Status, TeamPhaseStatus round2Status) {
        if (round1Status != null) {
            boolean shortlistedFromRound1 = round1Status.getEligibilityStatus() == TeamPhaseEligibilityStatus.SHORTLISTED
                || round1Status.isShortlistedForNextRound();
            if (!shortlistedFromRound1) {
                return false;
            }
            return round2Status == null || round2Status.getEligibilityStatus() != TeamPhaseEligibilityStatus.NOT_ELIGIBLE;
        }
        return round2Status != null && round2Status.getEligibilityStatus().canParticipateInPhase();
    }

    /**
     * Builds participant-facing result summary honoring immediate vs admin-published visibility.
     */
    @Transactional(readOnly = true)
    public ParticipantQuizResultDto buildParticipantResultView(Quiz quiz, UUID participantId) {
        Participant participant = participantRepository.findById(participantId)
            .orElseThrow(() -> new ResourceNotFoundException("Participant not found"));
        UUID teamId = participant.getTeam().getId();

        List<QuizAttempt> attempts = quizAttemptRepository
            .findByQuizIdAndParticipantIdOrderByAttemptNumberAsc(quiz.getId(), participantId);

        Optional<QuizAttempt> bestCompletedAttempt = attempts.stream()
            .filter(attempt -> attempt.getStatus().isCompleted())
            .max(java.util.Comparator
                .comparing(QuizAttempt::getScore, java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder()))
                .thenComparingInt(QuizAttempt::getAttemptNumber));

        boolean hasCompletedAttempt = bestCompletedAttempt.isPresent();
        QuizAttemptStatus latestAttemptStatus = bestCompletedAttempt
            .map(QuizAttempt::getStatus)
            .orElse(attempts.isEmpty() ? null : attempts.getLast().getStatus());
        int attemptsUsed = attempts.size();

        boolean resultsAvailable = quiz.isResultsVisibleImmediately() || quiz.isResultsPublished();
        if (!resultsAvailable) {
            return new ParticipantQuizResultDto(
                quiz.getId(),
                quiz.getTitle(),
                false,
                null,
                null,
                null,
                null,
                null,
                null,
                false,
                hasCompletedAttempt,
                latestAttemptStatus,
                attemptsUsed,
                quiz.getMaxAttempts(),
                null,
                null,
                null,
                null,
                null
            );
        }

        BigDecimal individualScore = bestCompletedAttempt
            .map(QuizAttempt::getScore)
            .orElse(null);

        Optional<TeamQuizResult> teamResult = teamQuizResultRepository.findByQuizIdAndTeamId(quiz.getId(), teamId);
        Optional<TeamPhaseStatus> round1Status = teamPhaseStatusRepository.findByTeamIdAndPhaseId(
            teamId,
            quiz.getPhase().getId()
        );
        Optional<TeamPhaseStatus> round2Status = teamPhaseStatusRepository.findByTeamIdAndPhasePhaseCode(
            teamId,
            PhaseCode.ROUND_2
        );
        boolean shortlistedForRound2 = isTeamEligibleForRound2(
            round1Status.orElse(null),
            round2Status.orElse(null)
        );
        TeamPhaseEligibilityStatus effectiveRound1Status = shortlistedForRound2
            ? TeamPhaseEligibilityStatus.SHORTLISTED
            : round1Status.map(TeamPhaseStatus::getEligibilityStatus).orElse(TeamPhaseEligibilityStatus.ELIGIBLE);

        return new ParticipantQuizResultDto(
            quiz.getId(),
            quiz.getTitle(),
            true,
            individualScore,
            quiz.getTotalMarks(),
            teamResult.map(TeamQuizResult::getTeamAverageScore).orElse(null),
            quiz.getQualifyingMark(),
            teamResult.map(TeamQuizResult::isMeetsQualifyingMark).orElse(null),
            effectiveRound1Status,
            shortlistedForRound2,
            hasCompletedAttempt,
            latestAttemptStatus,
            attemptsUsed,
            quiz.getMaxAttempts(),
            teamResult.map(TeamQuizResult::getTotalRegisteredMembers).orElse(null),
            teamResult.map(TeamQuizResult::getAttemptedMembersCount).orElse(null),
            teamResult.map(TeamQuizResult::getCompletedAttemptsCount).orElse(null),
            teamResult.map(TeamQuizResult::getAbsentMembersCount).orElse(null),
            teamResult.map(TeamQuizResult::getTotalScoreSum).orElse(null)
        );
    }
}
