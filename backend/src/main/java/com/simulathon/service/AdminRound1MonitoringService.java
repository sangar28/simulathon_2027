package com.simulathon.service;

import com.simulathon.dto.AdminQuizLeaderboardResponse;
import com.simulathon.dto.AdminQuizLeaderboardResponse.LeaderboardEntryDto;
import com.simulathon.dto.AdminShortlistDecisionRequest;
import com.simulathon.dto.AdminShortlistDecisionResponse;
import com.simulathon.dto.AdminShortlistDecisionResponse.PhaseStatusDto;
import com.simulathon.dto.AdminShortlistHistoryEntryDto;
import com.simulathon.dto.AdminTeamAttemptReviewResponse;
import com.simulathon.dto.AdminTeamAttemptReviewResponse.AttemptDetailDto;
import com.simulathon.dto.AdminTeamAttemptReviewResponse.MemberAttemptDto;
import com.simulathon.entity.Admin;
import com.simulathon.entity.CompetitionPhase;
import com.simulathon.entity.Participant;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.PhaseShortlistDecision;
import com.simulathon.entity.Quiz;
import com.simulathon.entity.QuizAttempt;
import com.simulathon.entity.QuizAttemptStatus;
import com.simulathon.entity.QuizStatus;
import com.simulathon.entity.ShortlistDecisionType;
import com.simulathon.entity.Team;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import com.simulathon.entity.TeamPhaseStatus;
import com.simulathon.entity.TeamQuizResult;
import com.simulathon.exception.InvalidCredentialsException;
import com.simulathon.exception.QuizDomainException;
import com.simulathon.exception.ResourceNotFoundException;
import com.simulathon.repository.AdminRepository;
import com.simulathon.repository.CompetitionPhaseRepository;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.PhaseShortlistDecisionRepository;
import com.simulathon.repository.QuizAttemptRepository;
import com.simulathon.repository.QuizRepository;
import com.simulathon.repository.TeamPhaseStatusRepository;
import com.simulathon.repository.TeamQuizResultRepository;
import com.simulathon.repository.TeamRepository;
import com.simulathon.security.AuthenticatedUser;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Admin monitoring service for Round 1 team leaderboard ranking, individual team
 * participant attempt review, manual Round 2 shortlisting, and decision audit history.
 */
@Service
public class AdminRound1MonitoringService {

    private static final Logger log = LoggerFactory.getLogger(AdminRound1MonitoringService.class);
    private static final int MAX_LEADERBOARD_PAGE_SIZE = 200;

    private final QuizRepository quizRepository;
    private final CompetitionPhaseRepository phaseRepository;
    private final TeamRepository teamRepository;
    private final ParticipantRepository participantRepository;
    private final QuizAttemptRepository attemptRepository;
    private final TeamQuizResultRepository teamQuizResultRepository;
    private final TeamPhaseStatusRepository teamPhaseStatusRepository;
    private final PhaseShortlistDecisionRepository shortlistDecisionRepository;
    private final AdminRepository adminRepository;
    private final TeamScoringAndShortlistService teamScoringAndShortlistService;
    private final QuizAttemptExpiryService expiryService;
    private final CompetitionScheduleDomainService scheduleDomainService;
    private final Clock utcClock;
    private final TransactionTemplate transactionTemplate;
    private final TransactionTemplate readOnlyTransaction;

    public AdminRound1MonitoringService(
        QuizRepository quizRepository,
        CompetitionPhaseRepository phaseRepository,
        TeamRepository teamRepository,
        ParticipantRepository participantRepository,
        QuizAttemptRepository attemptRepository,
        TeamQuizResultRepository teamQuizResultRepository,
        TeamPhaseStatusRepository teamPhaseStatusRepository,
        PhaseShortlistDecisionRepository shortlistDecisionRepository,
        AdminRepository adminRepository,
        TeamScoringAndShortlistService teamScoringAndShortlistService,
        QuizAttemptExpiryService expiryService,
        CompetitionScheduleDomainService scheduleDomainService,
        Clock utcClock,
        PlatformTransactionManager transactionManager
    ) {
        this.quizRepository = quizRepository;
        this.phaseRepository = phaseRepository;
        this.teamRepository = teamRepository;
        this.participantRepository = participantRepository;
        this.attemptRepository = attemptRepository;
        this.teamQuizResultRepository = teamQuizResultRepository;
        this.teamPhaseStatusRepository = teamPhaseStatusRepository;
        this.shortlistDecisionRepository = shortlistDecisionRepository;
        this.adminRepository = adminRepository;
        this.teamScoringAndShortlistService = teamScoringAndShortlistService;
        this.expiryService = expiryService;
        this.scheduleDomainService = scheduleDomainService;
        this.utcClock = utcClock;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        TransactionTemplate readTemplate = new TransactionTemplate(transactionManager);
        readTemplate.setReadOnly(true);
        this.readOnlyTransaction = readTemplate;
    }

    public AdminQuizLeaderboardResponse getLeaderboard(UUID quizId, int page, int size) {
        if (page < 0) {
            throw new QuizDomainException("Page index must not be negative");
        }
        if (size < 1 || size > MAX_LEADERBOARD_PAGE_SIZE) {
            throw new QuizDomainException(
                "Page size must be between 1 and " + MAX_LEADERBOARD_PAGE_SIZE
            );
        }

        return readOnlyTransaction.execute(status -> {
            Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz not found"));
            CompetitionPhase quizPhase = quiz.getPhase();

            Map<UUID, TeamPhaseStatus> sourcePhaseStatuses = teamPhaseStatusRepository.findByPhaseId(quizPhase.getId())
                .stream()
                .collect(Collectors.toMap(tps -> tps.getTeam().getId(), tps -> tps, (a, b) -> a));

            Map<UUID, TeamPhaseStatus> round2Statuses = phaseRepository.findByPhaseCode(PhaseCode.ROUND_2)
                .map(round2 -> teamPhaseStatusRepository.findByPhaseId(round2.getId()).stream()
                    .collect(Collectors.toMap(tps -> tps.getTeam().getId(), tps -> tps, (a, b) -> a)))
                .orElseGet(Map::of);

            List<Team> participatingTeams = resolveParticipatingTeams(quizPhase, sourcePhaseStatuses);
            Map<UUID, Integer> memberCountByTeam = new HashMap<>();
            for (Participant participant : participantRepository.findAll()) {
                memberCountByTeam.merge(participant.getTeam().getId(), 1, Integer::sum);
            }

            Map<UUID, TeamQuizResult> resultsByTeam = teamQuizResultRepository.findByQuizId(quizId).stream()
                .collect(Collectors.toMap(r -> r.getTeam().getId(), r -> r, (a, b) -> a));

            Map<UUID, Set<UUID>> attemptedParticipantIdsByTeam = attemptRepository
                .findByQuizIdOrderByStartedAtAsc(quizId)
                .stream()
                .collect(Collectors.groupingBy(
                    attempt -> attempt.getTeam().getId(),
                    Collectors.mapping(attempt -> attempt.getParticipant().getId(), Collectors.toSet())
                ));

            BigDecimal qualifyingMark = quiz.getQualifyingMark();
            List<LeaderboardEntryDto> unsorted = new ArrayList<>(participatingTeams.size());

            for (Team team : participatingTeams) {
                UUID teamId = team.getId();
                TeamQuizResult result = resultsByTeam.get(teamId);
                TeamPhaseStatus round1Status = sourcePhaseStatuses.get(teamId);
                TeamPhaseStatus round2Status = round2Statuses.get(teamId);

                int registeredCount = result != null
                    ? result.getTotalRegisteredMembers()
                    : memberCountByTeam.getOrDefault(teamId, 0);
                int attemptedCount = result != null
                    ? result.getAttemptedMembersCount()
                    : attemptedParticipantIdsByTeam.getOrDefault(teamId, Set.of()).size();
                int completedCount = result != null ? result.getCompletedAttemptsCount() : 0;
                int absentCount = result != null ? result.getAbsentMembersCount() : registeredCount;
                BigDecimal totalSum = result != null
                    ? result.getTotalScoreSum()
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                BigDecimal average = result != null
                    ? result.getTeamAverageScore()
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                boolean meetsQualifying = average.compareTo(qualifyingMark) >= 0;

                unsorted.add(new LeaderboardEntryDto(
                    0,
                    teamId,
                    team.getTeamRegistrationId(),
                    team.getTeamName(),
                    team.getCollegeName(),
                    registeredCount,
                    attemptedCount,
                    completedCount,
                    absentCount,
                    totalSum,
                    average,
                    qualifyingMark,
                    meetsQualifying,
                    round1Status != null ? round1Status.getEligibilityStatus() : TeamPhaseEligibilityStatus.ELIGIBLE,
                    round1Status != null && round1Status.isShortlistedForNextRound(),
                    round2Status != null ? round2Status.getEligibilityStatus() : TeamPhaseEligibilityStatus.NOT_ELIGIBLE
                ));
            }

            Comparator<LeaderboardEntryDto> rankingOrder = Comparator
                .comparing(LeaderboardEntryDto::teamAverageScore, Comparator.reverseOrder())
                .thenComparing(LeaderboardEntryDto::totalScoreSum, Comparator.reverseOrder())
                .thenComparing(LeaderboardEntryDto::completedAttemptsCount, Comparator.reverseOrder())
                .thenComparing(LeaderboardEntryDto::teamRegistrationId, Comparator.naturalOrder());

            unsorted.sort(rankingOrder);

            List<LeaderboardEntryDto> ranked = new ArrayList<>(unsorted.size());
            for (int i = 0; i < unsorted.size(); i++) {
                LeaderboardEntryDto e = unsorted.get(i);
                ranked.add(new LeaderboardEntryDto(
                    i + 1,
                    e.teamId(),
                    e.teamRegistrationId(),
                    e.teamName(),
                    e.collegeName(),
                    e.totalRegisteredMembers(),
                    e.attemptedMembersCount(),
                    e.completedAttemptsCount(),
                    e.absentMembersCount(),
                    e.totalScoreSum(),
                    e.teamAverageScore(),
                    e.qualifyingMark(),
                    e.meetsQualifyingMark(),
                    e.round1Status(),
                    e.shortlistedForRound2(),
                    e.round2EligibilityStatus()
                ));
            }

            long totalTeams = ranked.size();
            int totalPages = totalTeams == 0 ? 0 : (int) Math.ceil((double) totalTeams / size);
            int fromIdx = Math.min(page * size, ranked.size());
            int toIdx = Math.min(fromIdx + size, ranked.size());

            return new AdminQuizLeaderboardResponse(
                quiz.getId(),
                quiz.getTitle(),
                quizPhase.getPhaseCode(),
                qualifyingMark,
                page,
                size,
                totalTeams,
                totalPages,
                ranked.subList(fromIdx, toIdx)
            );
        });
    }

    public AdminTeamAttemptReviewResponse getTeamAttemptReview(UUID quizId, UUID teamId) {
        // Trigger lazy auto-submission for any overdue active attempts before building review
        List<UUID> overdueAttemptIds = readOnlyTransaction.execute(status -> {
            Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz not found"));
            Team team = teamRepository.findById(teamId)
                .orElseThrow(() -> new ResourceNotFoundException("Team not found"));
            assertTeamInPhase(team, quiz.getPhase());

            OffsetDateTime now = OffsetDateTime.now(utcClock);
            return attemptRepository.findByQuizIdAndTeamIdOrderByStartedAtAsc(quizId, teamId).stream()
                .filter(a -> a.getStatus() == QuizAttemptStatus.IN_PROGRESS)
                .filter(a -> scheduleDomainService.isAttemptExpired(a, now))
                .map(QuizAttempt::getId)
                .toList();
        });
        if (overdueAttemptIds != null) {
            for (UUID attemptId : overdueAttemptIds) {
                expiryService.checkAndAutoSubmitIfExpired(attemptId);
            }
        }

        return readOnlyTransaction.execute(status -> {
            Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz not found"));
            Team team = teamRepository.findById(teamId)
                .orElseThrow(() -> new ResourceNotFoundException("Team not found"));
            assertTeamInPhase(team, quiz.getPhase());

            List<Participant> members = participantRepository.findByTeamIdOrderByRoleAscFullNameAsc(teamId);
            Map<UUID, List<QuizAttempt>> attemptsByParticipant = attemptRepository
                .findByQuizIdAndTeamIdOrderByStartedAtAsc(quizId, teamId)
                .stream()
                .collect(Collectors.groupingBy(a -> a.getParticipant().getId()));

            List<MemberAttemptDto> memberDtos = new ArrayList<>(members.size());
            int attemptedMembersCount = 0;
            int completedAttemptsCount = 0;
            BigDecimal totalScoreSum = BigDecimal.ZERO;

            for (Participant member : members) {
                List<QuizAttempt> memberAttempts = attemptsByParticipant
                    .getOrDefault(member.getId(), List.of())
                    .stream()
                    .sorted(Comparator.comparingInt(QuizAttempt::getAttemptNumber))
                    .toList();

                if (!memberAttempts.isEmpty()) {
                    attemptedMembersCount++;
                }

                Optional<QuizAttempt> bestCompleted = memberAttempts.stream()
                    .filter(a -> a.getStatus().isCompleted())
                    .max(Comparator
                        .comparing(QuizAttempt::getScore, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparingInt(QuizAttempt::getAttemptNumber));

                if (bestCompleted.isPresent()) {
                    completedAttemptsCount++;
                }

                UUID countedId = bestCompleted.map(QuizAttempt::getId).orElse(null);
                Integer countedNumber = bestCompleted.map(QuizAttempt::getAttemptNumber).orElse(null);
                BigDecimal countedScore = bestCompleted
                    .map(QuizAttempt::getScore)
                    .orElse(BigDecimal.ZERO)
                    .setScale(2, RoundingMode.HALF_UP);
                totalScoreSum = totalScoreSum.add(countedScore);

                String effectiveStatus;
                if (memberAttempts.isEmpty()) {
                    effectiveStatus = "NOT_STARTED";
                } else if (bestCompleted.isPresent()) {
                    effectiveStatus = bestCompleted.get().getStatus().name();
                } else {
                    effectiveStatus = memberAttempts.getLast().getStatus().name();
                }

                List<AttemptDetailDto> attemptDetails = memberAttempts.stream()
                    .map(a -> new AttemptDetailDto(
                        a.getId(),
                        a.getAttemptNumber(),
                        a.getStatus(),
                        a.getStartedAt(),
                        a.getDeadlineAt(),
                        a.getSubmittedAt(),
                        a.isAutoSubmitted(),
                        a.getAnsweredCount(),
                        a.getTotalQuestions(),
                        a.getScore(),
                        a.getMaxPossibleScore(),
                        countedId != null && countedId.equals(a.getId())
                    ))
                    .toList();

                memberDtos.add(new MemberAttemptDto(
                    member.getId(),
                    member.getFullName(),
                    member.getEmail(),
                    member.getDepartment(),
                    member.getRole(),
                    effectiveStatus,
                    countedId,
                    countedNumber,
                    countedScore,
                    attemptDetails
                ));
            }

            int totalRegistered = members.size();
            int absentCount = totalRegistered - completedAttemptsCount;
            BigDecimal scaledSum = totalScoreSum.setScale(2, RoundingMode.HALF_UP);
            BigDecimal teamAverage = totalRegistered > 0
                ? scaledSum.divide(BigDecimal.valueOf(totalRegistered), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            BigDecimal qualifyingMark = quiz.getQualifyingMark();
            boolean meetsQualifying = teamAverage.compareTo(qualifyingMark) >= 0;

            Optional<TeamPhaseStatus> round1Status = teamPhaseStatusRepository.findByTeamIdAndPhaseId(
                teamId,
                quiz.getPhase().getId()
            );

            return new AdminTeamAttemptReviewResponse(
                quiz.getId(),
                quiz.getTitle(),
                quiz.getPhase().getPhaseCode(),
                team.getId(),
                team.getTeamRegistrationId(),
                team.getTeamName(),
                team.getCollegeName(),
                totalRegistered,
                attemptedMembersCount,
                completedAttemptsCount,
                absentCount,
                scaledSum,
                teamAverage,
                qualifyingMark,
                meetsQualifying,
                round1Status.map(TeamPhaseStatus::getEligibilityStatus).orElse(TeamPhaseEligibilityStatus.ELIGIBLE),
                round1Status.map(TeamPhaseStatus::isShortlistedForNextRound).orElse(false),
                memberDtos
            );
        });
    }

    public AdminShortlistDecisionResponse applyRound1ShortlistDecision(
        PhaseCode sourcePhaseCode,
        UUID teamId,
        AdminShortlistDecisionRequest request,
        AuthenticatedUser adminUser
    ) {
        if (sourcePhaseCode != PhaseCode.ROUND_1) {
            throw new QuizDomainException(
                "Manual Round 2 shortlisting is only supported for source phase ROUND_1"
            );
        }
        if (request.decision() != ShortlistDecisionType.SHORTLISTED
            && request.decision() != ShortlistDecisionType.REJECTED) {
            throw new QuizDomainException("Shortlist decision must be SHORTLISTED or REJECTED");
        }

        return transactionTemplate.execute(status -> {
            Admin admin = resolveAdmin(adminUser);
            CompetitionPhase sourcePhase = phaseRepository.findByPhaseCode(PhaseCode.ROUND_1)
                .orElseThrow(() -> new ResourceNotFoundException("Competition phase ROUND_1 is not configured"));
            CompetitionPhase targetPhase = phaseRepository.findByPhaseCode(PhaseCode.ROUND_2)
                .orElseThrow(() -> new ResourceNotFoundException("Competition phase ROUND_2 is not configured"));

            Team team = teamRepository.findById(teamId)
                .orElseThrow(() -> new ResourceNotFoundException("Team not found"));
            assertTeamInPhase(team, sourcePhase);

            TeamPhaseEligibilityStatus previousStatus = teamPhaseStatusRepository
                .findByTeamIdAndPhaseId(team.getId(), sourcePhase.getId())
                .map(TeamPhaseStatus::getEligibilityStatus)
                .orElse(TeamPhaseEligibilityStatus.ELIGIBLE);

            Optional<Quiz> referenceQuiz = resolveReferenceRound1Quiz(sourcePhase.getId(), request.quizId());
            BigDecimal referenceScore = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            BigDecimal qualifyingThreshold = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            if (referenceQuiz.isPresent()) {
                Quiz quiz = referenceQuiz.get();
                qualifyingThreshold = quiz.getQualifyingMark();
                referenceScore = teamQuizResultRepository.findByQuizIdAndTeamId(quiz.getId(), teamId)
                    .map(TeamQuizResult::getTeamAverageScore)
                    .orElse(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            }

            boolean shortlist = request.decision() == ShortlistDecisionType.SHORTLISTED;
            TeamPhaseStatus savedSourceStatus = teamScoringAndShortlistService.applyManualShortlistDecision(
                team,
                sourcePhase,
                targetPhase,
                shortlist,
                admin,
                referenceScore,
                qualifyingThreshold,
                request.remarks()
            );

            TeamPhaseStatus savedTargetStatus = teamPhaseStatusRepository
                .findByTeamIdAndPhaseId(team.getId(), targetPhase.getId())
                .orElseThrow(() -> new IllegalStateException("Expected ROUND_2 TeamPhaseStatus after decision"));

            log.info(
                "Admin {} recorded {} decision for team {} (ROUND_1 -> ROUND_2, referenceScore={}, threshold={})",
                admin.getId(),
                request.decision(),
                team.getTeamRegistrationId(),
                referenceScore,
                qualifyingThreshold
            );

            return new AdminShortlistDecisionResponse(
                team.getId(),
                team.getTeamRegistrationId(),
                team.getTeamName(),
                request.decision(),
                previousStatus,
                referenceScore,
                qualifyingThreshold,
                request.remarks(),
                admin.getUsername(),
                savedSourceStatus.getDecidedAt(),
                toPhaseStatusDto(savedSourceStatus),
                toPhaseStatusDto(savedTargetStatus)
            );
        });
    }

    public List<AdminShortlistHistoryEntryDto> getShortlistHistory(PhaseCode sourcePhaseCode, UUID teamId) {
        if (sourcePhaseCode != PhaseCode.ROUND_1) {
            throw new QuizDomainException("Shortlist history is only supported for source phase ROUND_1");
        }
        return readOnlyTransaction.execute(status -> {
            CompetitionPhase sourcePhase = phaseRepository.findByPhaseCode(PhaseCode.ROUND_1)
                .orElseThrow(() -> new ResourceNotFoundException("Competition phase ROUND_1 is not configured"));
            Team team = teamRepository.findById(teamId)
                .orElseThrow(() -> new ResourceNotFoundException("Team not found"));

            return shortlistDecisionRepository
                .findByTeamIdAndSourcePhaseIdOrderByDecidedAtAscCreatedAtAsc(team.getId(), sourcePhase.getId())
                .stream()
                .map(entry -> new AdminShortlistHistoryEntryDto(
                    entry.getId(),
                    team.getId(),
                    team.getTeamRegistrationId(),
                    team.getTeamName(),
                    entry.getSourcePhase().getPhaseCode(),
                    entry.getTargetPhase() != null ? entry.getTargetPhase().getPhaseCode() : null,
                    entry.getDecision(),
                    entry.getPreviousStatus(),
                    entry.getNewStatus(),
                    entry.getReferenceScore(),
                    entry.getQualifyingThresholdSnapshot(),
                    entry.getRemarks(),
                    entry.getDecidedByAdmin().getId(),
                    entry.getDecidedByAdmin().getUsername(),
                    entry.getDecidedAt()
                ))
                .toList();
        });
    }

    private List<Team> resolveParticipatingTeams(
        CompetitionPhase phase,
        Map<UUID, TeamPhaseStatus> phaseStatusesByTeam
    ) {
        if (phase.getPhaseCode() == PhaseCode.ROUND_1) {
            return teamRepository.findAllByOrderByTeamRegistrationIdAsc().stream()
                .filter(team -> {
                    TeamPhaseStatus status = phaseStatusesByTeam.get(team.getId());
                    return status == null || status.getEligibilityStatus() != TeamPhaseEligibilityStatus.NOT_ELIGIBLE;
                })
                .toList();
        }
        return phaseStatusesByTeam.values().stream()
            .filter(status -> status.getEligibilityStatus() != TeamPhaseEligibilityStatus.NOT_ELIGIBLE)
            .map(TeamPhaseStatus::getTeam)
            .sorted(Comparator.comparing(Team::getTeamRegistrationId))
            .toList();
    }

    private void assertTeamInPhase(Team team, CompetitionPhase phase) {
        Optional<TeamPhaseStatus> phaseStatus = teamPhaseStatusRepository.findByTeamIdAndPhaseId(
            team.getId(),
            phase.getId()
        );
        if (phase.getPhaseCode() == PhaseCode.ROUND_1) {
            if (phaseStatus.isPresent()
                && phaseStatus.get().getEligibilityStatus() == TeamPhaseEligibilityStatus.NOT_ELIGIBLE) {
                throw new QuizDomainException("Team is marked NOT_ELIGIBLE for ROUND_1");
            }
            return;
        }
        if (phaseStatus.isEmpty()
            || phaseStatus.get().getEligibilityStatus() == TeamPhaseEligibilityStatus.NOT_ELIGIBLE) {
            throw new QuizDomainException("Team is not eligible for competition phase " + phase.getPhaseCode());
        }
    }

    private Optional<Quiz> resolveReferenceRound1Quiz(UUID round1PhaseId, UUID requestedQuizId) {
        if (requestedQuizId != null) {
            Quiz quiz = quizRepository.findById(requestedQuizId)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz not found"));
            if (!quiz.getPhase().getId().equals(round1PhaseId)) {
                throw new QuizDomainException("Quiz does not belong to phase ROUND_1");
            }
            return Optional.of(quiz);
        }
        List<Quiz> round1Quizzes = quizRepository.findByPhaseIdOrderByCreatedAtDesc(round1PhaseId);
        return round1Quizzes.stream()
            .filter(q -> q.getStatus() != QuizStatus.ARCHIVED && q.getStatus() != QuizStatus.DRAFT)
            .findFirst()
            .or(() -> round1Quizzes.stream().findFirst());
    }

    private Admin resolveAdmin(AuthenticatedUser user) {
        if (user == null || user.id() == null || !"ADMIN".equals(user.accountType())) {
            throw new InvalidCredentialsException("Admin authentication required");
        }
        return adminRepository.findById(user.id())
            .filter(Admin::isActive)
            .orElseThrow(() -> new InvalidCredentialsException("Authenticated admin account is unavailable"));
    }

    private PhaseStatusDto toPhaseStatusDto(TeamPhaseStatus status) {
        return new PhaseStatusDto(
            status.getPhase().getId(),
            status.getPhase().getPhaseCode(),
            status.getEligibilityStatus(),
            status.isShortlistedForNextRound(),
            status.getEvaluationScore(),
            status.getAdminRemarks(),
            status.getDecidedAt()
        );
    }
}
