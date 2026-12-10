package com.simulathon.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simulathon.dto.AdminRound2TeamDetailResponse;
import com.simulathon.dto.AdminRound2TeamDetailResponse.AdminRound2FileDto;
import com.simulathon.dto.AdminRound2TeamDetailResponse.TeamMemberDto;
import com.simulathon.dto.AdminRound2TeamListResponse;
import com.simulathon.dto.AdminRound2TeamListResponse.AdminRound2TeamSummaryDto;
import com.simulathon.dto.AdminShortlistDecisionRequest;
import com.simulathon.dto.AdminShortlistDecisionResponse;
import com.simulathon.dto.AdminShortlistHistoryEntryDto;
import com.simulathon.dto.EvaluationCriteriaVersionDto;
import com.simulathon.dto.EvaluationCriteriaVersionDto.CriterionItemDto;
import com.simulathon.dto.Round2PolicyDto;
import com.simulathon.dto.SaveEvaluationRequest;
import com.simulathon.dto.SubmissionEvaluationDto;
import com.simulathon.dto.SubmissionEvaluationDto.CriterionScoreSnapshotDto;
import com.simulathon.dto.UpdateEvaluationCriteriaRequest;
import com.simulathon.dto.UpdateRound2PolicyRequest;
import com.simulathon.entity.Admin;
import com.simulathon.entity.CompetitionPhase;
import com.simulathon.entity.EvaluationStatus;
import com.simulathon.entity.Participant;
import com.simulathon.entity.ParticipantRole;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.PhaseEvaluationCriteriaItem;
import com.simulathon.entity.PhaseEvaluationCriteriaVersion;
import com.simulathon.entity.PhaseShortlistDecision;
import com.simulathon.entity.PhaseSubmission;
import com.simulathon.entity.PhaseSubmissionEvaluation;
import com.simulathon.entity.PhaseSubmissionFile;
import com.simulathon.entity.PhaseSubmissionStatus;
import com.simulathon.entity.ShortlistDecisionType;
import com.simulathon.entity.SubmissionFileUploadStatus;
import com.simulathon.entity.Team;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import com.simulathon.entity.TeamPhaseStatus;
import com.simulathon.exception.InvalidCredentialsException;
import com.simulathon.exception.QuizConflictException;
import com.simulathon.exception.QuizDomainException;
import com.simulathon.exception.ResourceNotFoundException;
import com.simulathon.repository.AdminRepository;
import com.simulathon.repository.CompetitionPhaseRepository;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.PhaseEvaluationCriteriaItemRepository;
import com.simulathon.repository.PhaseEvaluationCriteriaVersionRepository;
import com.simulathon.repository.PhaseShortlistDecisionRepository;
import com.simulathon.repository.PhaseSubmissionEvaluationRepository;
import com.simulathon.repository.PhaseSubmissionFileRepository;
import com.simulathon.repository.PhaseSubmissionRepository;
import com.simulathon.repository.TeamPhaseStatusRepository;
import com.simulathon.repository.TeamRepository;
import com.simulathon.security.AuthenticatedUser;
import com.simulathon.service.Round2ParticipantSubmissionService.AuthorizedDownloadStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin operations for Round 2: upload policy management, eligible submission review,
 * versioned criteria and auditable evaluations, manual Round 3 shortlisting,
 * secure Drive file preview/download/ZIP export, and Round 3 shortlisted Excel export.
 */
@Service
public class Round2AdminService {

    private static final Logger log = LoggerFactory.getLogger(Round2AdminService.class);
    private static final int MAX_PAGE_SIZE = 200;
    private static final int MAX_FILTER_LENGTH = 200;
    private static final UUID MISSING_PHASE_SENTINEL = new UUID(0L, 0L);
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100.00");
    private static final String SHORTLIST_EXPORT_FILENAME = "thiran-2027-round3-shortlisted-teams.xlsx";

    private static final List<String> SHORTLIST_EXPORT_HEADERS = List.of(
        "Serial Number",
        "Team Registration ID",
        "Team Name",
        "College",
        "Team Leader",
        "Leader Contact",
        "Team Members",
        "Evaluation Score",
        "Shortlist Status",
        "Admin Remarks"
    );

    private static final int[] SHORTLIST_EXPORT_WIDTHS = {
        15 * 256,
        22 * 256,
        28 * 256,
        34 * 256,
        24 * 256,
        34 * 256,
        46 * 256,
        18 * 256,
        20 * 256,
        40 * 256
    };

    private static final List<SubmissionFileUploadStatus> ADMIN_VISIBLE_FILE_STATUSES = List.of(
        SubmissionFileUploadStatus.UPLOADED,
        SubmissionFileUploadStatus.FAILED,
        SubmissionFileUploadStatus.PENDING_UPLOAD,
        SubmissionFileUploadStatus.UPLOADING
    );

    private final CompetitionPhaseRepository phaseRepository;
    private final TeamRepository teamRepository;
    private final ParticipantRepository participantRepository;
    private final AdminRepository adminRepository;
    private final TeamPhaseStatusRepository teamPhaseStatusRepository;
    private final PhaseShortlistDecisionRepository shortlistDecisionRepository;
    private final PhaseSubmissionRepository submissionRepository;
    private final PhaseSubmissionFileRepository fileRepository;
    private final PhaseEvaluationCriteriaVersionRepository criteriaVersionRepository;
    private final PhaseEvaluationCriteriaItemRepository criteriaItemRepository;
    private final PhaseSubmissionEvaluationRepository evaluationRepository;
    private final Round2PolicyService policyService;
    private final SubmissionFileValidationService fileValidationService;
    private final TeamScoringAndShortlistService teamScoringAndShortlistService;
    private final GoogleDriveClient googleDriveClient;
    private final ObjectMapper objectMapper;
    private final Clock utcClock;

    public Round2AdminService(
        CompetitionPhaseRepository phaseRepository,
        TeamRepository teamRepository,
        ParticipantRepository participantRepository,
        AdminRepository adminRepository,
        TeamPhaseStatusRepository teamPhaseStatusRepository,
        PhaseShortlistDecisionRepository shortlistDecisionRepository,
        PhaseSubmissionRepository submissionRepository,
        PhaseSubmissionFileRepository fileRepository,
        PhaseEvaluationCriteriaVersionRepository criteriaVersionRepository,
        PhaseEvaluationCriteriaItemRepository criteriaItemRepository,
        PhaseSubmissionEvaluationRepository evaluationRepository,
        Round2PolicyService policyService,
        SubmissionFileValidationService fileValidationService,
        TeamScoringAndShortlistService teamScoringAndShortlistService,
        GoogleDriveClient googleDriveClient,
        ObjectMapper objectMapper,
        Clock utcClock
    ) {
        this.phaseRepository = phaseRepository;
        this.teamRepository = teamRepository;
        this.participantRepository = participantRepository;
        this.adminRepository = adminRepository;
        this.teamPhaseStatusRepository = teamPhaseStatusRepository;
        this.shortlistDecisionRepository = shortlistDecisionRepository;
        this.submissionRepository = submissionRepository;
        this.fileRepository = fileRepository;
        this.criteriaVersionRepository = criteriaVersionRepository;
        this.criteriaItemRepository = criteriaItemRepository;
        this.evaluationRepository = evaluationRepository;
        this.policyService = policyService;
        this.fileValidationService = fileValidationService;
        this.teamScoringAndShortlistService = teamScoringAndShortlistService;
        this.googleDriveClient = googleDriveClient;
        this.objectMapper = objectMapper;
        this.utcClock = utcClock;
    }

    @Transactional
    public Round2PolicyDto getUploadPolicy() {
        return policyService.getRound2Policy();
    }

    @Transactional
    public Round2PolicyDto updateUploadPolicy(UpdateRound2PolicyRequest request, AuthenticatedUser adminUser) {
        Admin admin = resolveAdmin(adminUser);
        return policyService.updateRound2Policy(request, admin);
    }

    @Transactional
    public EvaluationCriteriaVersionDto getActiveCriteria() {
        CompetitionPhase round2 = getRound2PhaseOrThrow();
        PhaseEvaluationCriteriaVersion active = ensureActiveCriteriaVersion(round2);
        return toCriteriaDto(active);
    }

    @Transactional(readOnly = true)
    public List<EvaluationCriteriaVersionDto> listCriteriaVersions() {
        CompetitionPhase round2 = getRound2PhaseOrThrow();
        return criteriaVersionRepository.findByPhaseIdOrderByVersionNumberDesc(round2.getId()).stream()
            .map(this::toCriteriaDto)
            .toList();
    }

    @Transactional
    public EvaluationCriteriaVersionDto updateCriteria(
        UpdateEvaluationCriteriaRequest request,
        AuthenticatedUser adminUser
    ) {
        Admin admin = resolveAdmin(adminUser);
        CompetitionPhase round2 = getRound2PhaseOrThrow();

        Set<String> seenNames = new HashSet<>();
        BigDecimal weightSum = BigDecimal.ZERO;
        for (UpdateEvaluationCriteriaRequest.CriterionInput item : request.items()) {
            String normalizedName = item.name().trim().toLowerCase(Locale.ROOT);
            if (!seenNames.add(normalizedName)) {
                throw new QuizDomainException("Duplicate evaluation criterion name: " + item.name().trim());
            }
            weightSum = weightSum.add(item.weightPercent().setScale(2, RoundingMode.HALF_UP));
        }

        if (weightSum.compareTo(ONE_HUNDRED) != 0) {
            throw new QuizDomainException(
                "Total weight of all evaluation criteria must equal 100.00% (currently " + weightSum + "%)"
            );
        }

        for (PhaseEvaluationCriteriaVersion existing : criteriaVersionRepository.findByPhaseIdOrderByVersionNumberDesc(round2.getId())) {
            if (existing.isActive()) {
                existing.setActive(false);
                criteriaVersionRepository.save(existing);
            }
        }

        int nextVersion = criteriaVersionRepository.findMaxVersionNumberByPhaseId(round2.getId()) + 1;
        PhaseEvaluationCriteriaVersion newVersion = new PhaseEvaluationCriteriaVersion();
        newVersion.setPhase(round2);
        newVersion.setVersionNumber(nextVersion);
        newVersion.setActive(true);
        newVersion.setProposedDefault(false);
        newVersion.setTotalWeight(ONE_HUNDRED);
        newVersion.setNotes(trimToNull(request.notes()));
        newVersion.setCreatedByAdmin(admin);
        PhaseEvaluationCriteriaVersion savedVersion = criteriaVersionRepository.saveAndFlush(newVersion);

        int order = 1;
        for (UpdateEvaluationCriteriaRequest.CriterionInput input : request.items()) {
            PhaseEvaluationCriteriaItem item = new PhaseEvaluationCriteriaItem();
            item.setCriteriaVersion(savedVersion);
            item.setDisplayOrder(order++);
            item.setName(input.name().trim());
            item.setDescription(trimToNull(input.description()));
            item.setWeightPercent(input.weightPercent().setScale(2, RoundingMode.HALF_UP));
            item.setMaxScore(input.maxScore().setScale(2, RoundingMode.HALF_UP));
            criteriaItemRepository.save(item);
        }
        criteriaItemRepository.flush();

        log.info("Admin {} created Round 2 evaluation criteria version {}", admin.getId(), nextVersion);
        return toCriteriaDto(savedVersion);
    }

    @Transactional(readOnly = true)
    public AdminRound2TeamListResponse listSubmissions(
        String search,
        String college,
        String submissionStatus,
        String shortlistStatus,
        int page,
        int size
    ) {
        if (page < 0) {
            throw new QuizDomainException("Page index must not be negative");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new QuizDomainException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }

        String normalizedSearch = normalizeFilterWithMaxLength(search, "Search filter");
        String normalizedCollege = normalizeFilterWithMaxLength(college, "College filter");
        String normalizedSubStatus = normalizeFilterWithMaxLength(submissionStatus, "Submission status filter");
        String normalizedShortlist = normalizeFilterWithMaxLength(shortlistStatus, "Shortlist status filter");

        CompetitionPhase round2 = getRound2PhaseOrThrow();
        UUID round2PhaseId = round2.getId();
        UUID round1PhaseId = phaseRepository.findByPhaseCode(PhaseCode.ROUND_1)
            .map(CompetitionPhase::getId)
            .orElse(MISSING_PHASE_SENTINEL);
        UUID round3PhaseId = phaseRepository.findByPhaseCode(PhaseCode.ROUND_3)
            .map(CompetitionPhase::getId)
            .orElse(MISSING_PHASE_SENTINEL);

        List<Object[]> statsRows = teamRepository.findRound2SummaryStats(round1PhaseId, round2PhaseId, round3PhaseId);
        Object[] stats = statsRows.isEmpty() ? new Object[7] : statsRows.get(0);
        long totalEligibleTeams = toLong(stats[0]);
        long submittedCount = toLong(stats[1]);
        long draftCount = toLong(stats[2]);
        long notStartedCount = toLong(stats[3]);
        long evaluatedCount = toLong(stats[4]);
        long shortlistedCount = toLong(stats[5]);
        long rejectedCount = toLong(stats[6]);

        List<String> availableColleges = teamRepository.findRound2AvailableColleges(round1PhaseId, round2PhaseId)
            .stream()
            .sorted(String.CASE_INSENSITIVE_ORDER)
            .toList();

        Page<UUID> teamIdPage = teamRepository.findEligibleRound2TeamIdsPage(
            round1PhaseId,
            round2PhaseId,
            round3PhaseId,
            normalizedSearch != null ? normalizedSearch : "",
            normalizedCollege != null ? normalizedCollege : "",
            normalizedSubStatus != null ? normalizedSubStatus : "",
            normalizedShortlist != null ? normalizedShortlist : "",
            PageRequest.of(page, size)
        );

        List<UUID> pageTeamIds = teamIdPage.getContent();
        if (pageTeamIds.isEmpty()) {
            return new AdminRound2TeamListResponse(
                totalEligibleTeams,
                submittedCount,
                draftCount,
                notStartedCount,
                evaluatedCount,
                shortlistedCount,
                rejectedCount,
                teamIdPage.getTotalElements(),
                page,
                size,
                teamIdPage.getTotalPages(),
                availableColleges,
                List.of()
            );
        }

        Map<UUID, Team> teamsById = teamRepository.findByIdIn(pageTeamIds).stream()
            .collect(Collectors.toMap(Team::getId, t -> t));
        Map<UUID, List<Participant>> participantsByTeam = new HashMap<>();
        for (Participant participant : participantRepository.findByTeamIdInOrderByRoleAscFullNameAsc(pageTeamIds)) {
            participantsByTeam.computeIfAbsent(participant.getTeam().getId(), ignored -> new ArrayList<>()).add(participant);
        }
        Map<UUID, TeamPhaseStatus> round2Statuses = teamPhaseStatusRepository
            .findByPhaseIdAndTeamIdIn(round2PhaseId, pageTeamIds).stream()
            .collect(Collectors.toMap(tps -> tps.getTeam().getId(), tps -> tps, (a, b) -> a));
        Map<UUID, TeamPhaseStatus> round3Statuses = !MISSING_PHASE_SENTINEL.equals(round3PhaseId)
            ? teamPhaseStatusRepository.findByPhaseIdAndTeamIdIn(round3PhaseId, pageTeamIds).stream()
                .collect(Collectors.toMap(tps -> tps.getTeam().getId(), tps -> tps, (a, b) -> a))
            : Map.of();
        Map<UUID, PhaseSubmission> submissionsByTeam = submissionRepository
            .findByPhaseIdAndTeamIdIn(round2PhaseId, pageTeamIds).stream()
            .collect(Collectors.toMap(s -> s.getTeam().getId(), s -> s, (a, b) -> a));

        List<UUID> submissionIds = submissionsByTeam.values().stream()
            .map(PhaseSubmission::getId)
            .toList();
        Map<UUID, Integer> uploadedFileCountBySubmission = new HashMap<>();
        if (!submissionIds.isEmpty()) {
            for (Object[] row : fileRepository.countUploadedFilesBySubmissionIds(submissionIds)) {
                UUID submissionId = (UUID) row[0];
                int count = ((Number) row[1]).intValue();
                uploadedFileCountBySubmission.put(submissionId, count);
            }
        }

        List<AdminRound2TeamSummaryDto> pageSummaries = new ArrayList<>(pageTeamIds.size());
        for (UUID teamId : pageTeamIds) {
            Team team = teamsById.get(teamId);
            if (team == null) {
                continue;
            }
            List<Participant> roster = participantsByTeam.getOrDefault(teamId, List.of());
            Participant leader = findLeader(roster);
            PhaseSubmission submission = submissionsByTeam.get(teamId);
            TeamPhaseStatus r2Status = round2Statuses.get(teamId);
            TeamPhaseStatus r3Status = round3Statuses.get(teamId);

            PhaseSubmissionStatus subStatus = submission != null ? submission.getStatus() : null;
            TeamPhaseEligibilityStatus round2Eligibility = r2Status != null
                ? r2Status.getEligibilityStatus()
                : TeamPhaseEligibilityStatus.ELIGIBLE;
            TeamPhaseEligibilityStatus round3Eligibility = r3Status != null
                ? r3Status.getEligibilityStatus()
                : TeamPhaseEligibilityStatus.NOT_ELIGIBLE;
            boolean shortlistedForRound3 = (r2Status != null && r2Status.isShortlistedForNextRound())
                || round2Eligibility == TeamPhaseEligibilityStatus.SHORTLISTED
                || round3Eligibility.canParticipateInPhase();

            pageSummaries.add(new AdminRound2TeamSummaryDto(
                teamId,
                team.getTeamRegistrationId(),
                team.getTeamName(),
                team.getCollegeName(),
                leader != null ? leader.getFullName() : "",
                leader != null ? leader.getEmail() : "",
                leader != null ? leader.getPhone() : "",
                roster.size(),
                submission != null ? submission.getId() : null,
                submission != null ? submission.getTitle() : null,
                subStatus,
                submission != null ? uploadedFileCountBySubmission.getOrDefault(submission.getId(), 0) : 0,
                submission != null ? submission.getSubmittedAt() : null,
                submission != null ? submission.getEvaluationScore() : null,
                submission != null && submission.isEvaluationFinalized(),
                round2Eligibility,
                shortlistedForRound3,
                round3Eligibility
            ));
        }

        return new AdminRound2TeamListResponse(
            totalEligibleTeams,
            submittedCount,
            draftCount,
            notStartedCount,
            evaluatedCount,
            shortlistedCount,
            rejectedCount,
            teamIdPage.getTotalElements(),
            page,
            size,
            teamIdPage.getTotalPages(),
            availableColleges,
            pageSummaries
        );
    }

    @Transactional
    public AdminRound2TeamDetailResponse getTeamSubmissionDetail(UUID teamId) {
        CompetitionPhase round2 = getRound2PhaseOrThrow();
        Team team = teamRepository.findById(teamId)
            .orElseThrow(() -> new ResourceNotFoundException("Team not found"));
        assertTeamEligibleForRound2(team, round2);

        List<Participant> roster = participantRepository.findByTeamIdOrderByRoleAscFullNameAsc(teamId);
        List<TeamMemberDto> memberDtos = roster.stream()
            .map(p -> new TeamMemberDto(
                p.getId(),
                p.getFullName(),
                p.getEmail(),
                p.getPhone(),
                p.getDepartment(),
                p.getRole()
            ))
            .toList();
        TeamMemberDto leaderDto = memberDtos.stream()
            .filter(m -> m.role() == ParticipantRole.LEADER)
            .findFirst()
            .orElse(null);

        TeamPhaseStatus round2Status = teamPhaseStatusRepository
            .findByTeamIdAndPhaseId(teamId, round2.getId())
            .orElse(null);
        TeamPhaseStatus round3Status = teamPhaseStatusRepository
            .findByTeamIdAndPhasePhaseCode(teamId, PhaseCode.ROUND_3)
            .orElse(null);

        TeamPhaseEligibilityStatus round2Eligibility = round2Status != null
            ? round2Status.getEligibilityStatus()
            : TeamPhaseEligibilityStatus.ELIGIBLE;
        TeamPhaseEligibilityStatus round3Eligibility = round3Status != null
            ? round3Status.getEligibilityStatus()
            : TeamPhaseEligibilityStatus.NOT_ELIGIBLE;
        boolean shortlistedForRound3 = (round2Status != null && round2Status.isShortlistedForNextRound())
            || round2Eligibility == TeamPhaseEligibilityStatus.SHORTLISTED
            || round3Eligibility.canParticipateInPhase();

        PhaseSubmission submission = submissionRepository
            .findByPhaseIdAndTeamId(round2.getId(), teamId)
            .orElse(null);

        List<AdminRound2FileDto> fileDtos = submission != null
            ? fileRepository.findBySubmissionIdAndUploadStatusInOrderByCreatedAtAsc(
                submission.getId(),
                ADMIN_VISIBLE_FILE_STATUSES
            ).stream().map(this::toAdminFileDto).toList()
            : List.of();

        EvaluationCriteriaVersionDto activeCriteria = toCriteriaDto(ensureActiveCriteriaVersion(round2));

        List<SubmissionEvaluationDto> historyDtos = submission != null
            ? evaluationRepository.findBySubmissionIdOrderByCreatedAtDesc(submission.getId()).stream()
                .map(this::toEvaluationDto)
                .toList()
            : List.of();

        SubmissionEvaluationDto currentDraft = historyDtos.stream()
            .filter(e -> e.evaluationStatus() == EvaluationStatus.DRAFT)
            .findFirst()
            .orElse(null);

        List<AdminShortlistHistoryEntryDto> shortlistHistory = shortlistDecisionRepository
            .findByTeamIdAndSourcePhaseIdOrderByDecidedAtAscCreatedAtAsc(teamId, round2.getId())
            .stream()
            .map(entry -> toShortlistHistoryDto(entry, team))
            .toList();

        return new AdminRound2TeamDetailResponse(
            team.getId(),
            team.getTeamRegistrationId(),
            team.getTeamName(),
            team.getCollegeName(),
            memberDtos.size(),
            memberDtos,
            leaderDto,
            round2Eligibility,
            round3Eligibility,
            shortlistedForRound3,
            submission != null ? submission.getId() : null,
            submission != null ? submission.getTitle() : null,
            submission != null ? submission.getSummary() : null,
            submission != null ? submission.getNotes() : null,
            submission != null ? submission.getDeliverableUrl() : null,
            submission != null ? submission.getStatus() : null,
            submission != null ? submission.getSubmittedAt() : null,
            submission != null ? submission.getUpdatedAt() : null,
            submission != null && submission.getSubmittedByParticipant() != null
                ? submission.getSubmittedByParticipant().getFullName()
                : null,
            submission != null && submission.getLastModifiedByParticipant() != null
                ? submission.getLastModifiedByParticipant().getFullName()
                : null,
            submission != null ? submission.getEvaluationScore() : null,
            submission != null && submission.isEvaluationFinalized(),
            submission != null ? submission.getEvaluationCriteriaVersion() : null,
            submission != null ? submission.getEvaluationRemarks() : null,
            submission != null && submission.getEvaluatedByAdmin() != null
                ? submission.getEvaluatedByAdmin().getUsername()
                : null,
            submission != null ? submission.getEvaluatedAt() : null,
            fileDtos,
            activeCriteria,
            currentDraft,
            historyDtos,
            shortlistHistory
        );
    }

    @Transactional
    public SubmissionEvaluationDto saveEvaluation(
        UUID teamId,
        SaveEvaluationRequest request,
        AuthenticatedUser adminUser
    ) {
        Admin admin = resolveAdmin(adminUser);
        CompetitionPhase round2 = getRound2PhaseOrThrow();
        Team team = teamRepository.findById(teamId)
            .orElseThrow(() -> new ResourceNotFoundException("Team not found"));
        assertTeamEligibleForRound2(team, round2);

        PhaseSubmission submission = submissionRepository
            .findByPhaseIdAndTeamIdForUpdate(round2.getId(), teamId)
            .orElseThrow(() -> new QuizDomainException(
                "Team has not created a Round 2 submission yet"
            ));

        PhaseEvaluationCriteriaVersion criteriaVersion = criteriaVersionRepository
            .findById(request.criteriaVersionId())
            .filter(v -> v.getPhase().getId().equals(round2.getId()))
            .orElseThrow(() -> new ResourceNotFoundException("Evaluation criteria version not found for Round 2"));

        List<PhaseEvaluationCriteriaItem> items = criteriaItemRepository
            .findByCriteriaVersionIdOrderByDisplayOrderAsc(criteriaVersion.getId());
        if (items.isEmpty()) {
            throw new QuizDomainException("Selected evaluation criteria version has no criteria items");
        }

        Map<UUID, SaveEvaluationRequest.CriterionScoreInput> inputByItemId = new HashMap<>();
        for (SaveEvaluationRequest.CriterionScoreInput scoreInput : request.scores()) {
            if (inputByItemId.putIfAbsent(scoreInput.criterionItemId(), scoreInput) != null) {
                throw new QuizDomainException("Duplicate criterion score entry detected");
            }
        }

        List<CriterionScoreSnapshotDto> snapshots = new ArrayList<>(items.size());
        BigDecimal totalWeighted = BigDecimal.ZERO;

        for (PhaseEvaluationCriteriaItem item : items) {
            SaveEvaluationRequest.CriterionScoreInput input = inputByItemId.get(item.getId());
            if (input == null) {
                throw new QuizDomainException("Missing score for criterion: " + item.getName());
            }
            BigDecimal awarded = input.awardedScore().setScale(2, RoundingMode.HALF_UP);
            if (awarded.compareTo(BigDecimal.ZERO) < 0 || awarded.compareTo(item.getMaxScore()) > 0) {
                throw new QuizDomainException(
                    "Score for '" + item.getName() + "' must be between 0 and " + item.getMaxScore()
                );
            }

            BigDecimal ratio = awarded.divide(item.getMaxScore(), MathContext.DECIMAL128);
            BigDecimal weightedContribution = ratio
                .multiply(item.getWeightPercent(), MathContext.DECIMAL128)
                .setScale(2, RoundingMode.HALF_UP);
            totalWeighted = totalWeighted.add(weightedContribution);

            snapshots.add(new CriterionScoreSnapshotDto(
                item.getId(),
                item.getName(),
                item.getWeightPercent(),
                item.getMaxScore(),
                awarded,
                weightedContribution,
                trimToNull(input.comment())
            ));
        }

        BigDecimal finalScore = totalWeighted.setScale(2, RoundingMode.HALF_UP);
        String snapshotJson = writeSnapshotsJson(snapshots);
        OffsetDateTime now = OffsetDateTime.now(utcClock);
        String remarks = trimToNull(request.remarks());

        PhaseSubmissionEvaluation evaluation = evaluationRepository
            .findFirstBySubmissionIdAndEvaluationStatusOrderByUpdatedAtDesc(
                submission.getId(),
                EvaluationStatus.DRAFT
            )
            .orElseGet(PhaseSubmissionEvaluation::new);

        evaluation.setSubmission(submission);
        evaluation.setCriteriaVersion(criteriaVersion);
        evaluation.setTotalWeightedScore(finalScore);
        evaluation.setRemarks(remarks);
        evaluation.setCriterionScoresJson(snapshotJson);
        evaluation.setEvaluatedByAdmin(admin);

        if (request.finalizeEvaluation()) {
            evaluation.setEvaluationStatus(EvaluationStatus.FINALIZED);
            evaluation.setFinalizedAt(now);

            submission.setEvaluationScore(finalScore);
            submission.setEvaluationRemarks(remarks);
            submission.setEvaluatedByAdmin(admin);
            submission.setEvaluatedAt(now);
            submission.setEvaluationCriteriaVersion(criteriaVersion.getVersionNumber());
            submission.setEvaluationFinalized(true);
            submission.setStatus(PhaseSubmissionStatus.EVALUATED);
            submissionRepository.saveAndFlush(submission);

            teamPhaseStatusRepository.findByTeamIdAndPhaseId(teamId, round2.getId())
                .ifPresent(tps -> {
                    tps.setEvaluationScore(finalScore);
                    teamPhaseStatusRepository.saveAndFlush(tps);
                });
        } else {
            evaluation.setEvaluationStatus(EvaluationStatus.DRAFT);
            evaluation.setFinalizedAt(null);
            if (submission.getStatus() == PhaseSubmissionStatus.SUBMITTED) {
                submission.setStatus(PhaseSubmissionStatus.UNDER_REVIEW);
                submissionRepository.saveAndFlush(submission);
            }
        }

        PhaseSubmissionEvaluation savedEval = evaluationRepository.saveAndFlush(evaluation);
        log.info(
            "Admin {} saved Round 2 {} evaluation for team {} (score={}, criteriaVersion={})",
            admin.getId(),
            savedEval.getEvaluationStatus(),
            team.getTeamRegistrationId(),
            finalScore,
            criteriaVersion.getVersionNumber()
        );
        return toEvaluationDto(savedEval);
    }

    @Transactional
    public AdminShortlistDecisionResponse applyRound2ShortlistDecision(
        UUID teamId,
        AdminShortlistDecisionRequest request,
        AuthenticatedUser adminUser
    ) {
        if (request.decision() != ShortlistDecisionType.SHORTLISTED
            && request.decision() != ShortlistDecisionType.REJECTED) {
            throw new QuizDomainException("Shortlist decision must be SHORTLISTED or REJECTED");
        }

        Admin admin = resolveAdmin(adminUser);
        CompetitionPhase sourcePhase = getRound2PhaseOrThrow();
        CompetitionPhase targetPhase = phaseRepository.findByPhaseCode(PhaseCode.ROUND_3)
            .orElseThrow(() -> new ResourceNotFoundException("Competition phase ROUND_3 is not configured"));

        Team team = teamRepository.findById(teamId)
            .orElseThrow(() -> new ResourceNotFoundException("Team not found"));
        assertTeamEligibleForRound2(team, sourcePhase);

        TeamPhaseEligibilityStatus previousStatus = teamPhaseStatusRepository
            .findByTeamIdAndPhaseId(teamId, sourcePhase.getId())
            .map(TeamPhaseStatus::getEligibilityStatus)
            .orElse(TeamPhaseEligibilityStatus.ELIGIBLE);

        boolean shortlist = request.decision() == ShortlistDecisionType.SHORTLISTED;
        if (shortlist && previousStatus == TeamPhaseEligibilityStatus.SHORTLISTED) {
            throw new QuizConflictException("Team is already marked SHORTLISTED for Round 3");
        }
        if (!shortlist && previousStatus == TeamPhaseEligibilityStatus.REJECTED) {
            throw new QuizConflictException("Team is already marked REJECTED for Round 3");
        }

        BigDecimal referenceScore = submissionRepository.findByPhaseIdAndTeamId(sourcePhase.getId(), teamId)
            .map(PhaseSubmission::getEvaluationScore)
            .orElse(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        if (referenceScore == null) {
            referenceScore = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }

        TeamPhaseStatus savedSourceStatus = teamScoringAndShortlistService.applyManualShortlistDecision(
            team,
            sourcePhase,
            targetPhase,
            shortlist,
            admin,
            referenceScore,
            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
            request.remarks()
        );

        TeamPhaseStatus savedTargetStatus = teamPhaseStatusRepository
            .findByTeamIdAndPhaseId(teamId, targetPhase.getId())
            .orElseThrow(() -> new IllegalStateException("Expected ROUND_3 TeamPhaseStatus after decision"));

        log.info(
            "Admin {} recorded {} decision for team {} (ROUND_2 -> ROUND_3, evaluationScore={})",
            admin.getId(),
            request.decision(),
            team.getTeamRegistrationId(),
            referenceScore
        );

        return new AdminShortlistDecisionResponse(
            team.getId(),
            team.getTeamRegistrationId(),
            team.getTeamName(),
            request.decision(),
            previousStatus,
            referenceScore,
            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
            request.remarks(),
            admin.getUsername(),
            savedSourceStatus.getDecidedAt(),
            toPhaseStatusDto(savedSourceStatus),
            toPhaseStatusDto(savedTargetStatus)
        );
    }

    @Transactional(readOnly = true)
    public List<AdminShortlistHistoryEntryDto> getRound2ShortlistHistory(UUID teamId) {
        CompetitionPhase round2 = getRound2PhaseOrThrow();
        Team team = teamRepository.findById(teamId)
            .orElseThrow(() -> new ResourceNotFoundException("Team not found"));

        return shortlistDecisionRepository
            .findByTeamIdAndSourcePhaseIdOrderByDecidedAtAscCreatedAtAsc(team.getId(), round2.getId())
            .stream()
            .map(entry -> toShortlistHistoryDto(entry, team))
            .toList();
    }

    @Transactional(readOnly = true)
    public List<AdminShortlistHistoryEntryDto> listAllRound2ShortlistHistory() {
        CompetitionPhase round2 = getRound2PhaseOrThrow();
        return shortlistDecisionRepository
            .findBySourcePhaseIdOrderByDecidedAtDescCreatedAtDesc(round2.getId())
            .stream()
            .map(entry -> toShortlistHistoryDto(entry, entry.getTeam()))
            .toList();
    }

    @Transactional(readOnly = true)
    public AuthorizedDownloadStream openAdminFileStream(UUID teamId, UUID fileId) {
        CompetitionPhase round2 = getRound2PhaseOrThrow();
        PhaseSubmission submission = submissionRepository
            .findByPhaseIdAndTeamId(round2.getId(), teamId)
            .orElseThrow(() -> new ResourceNotFoundException("Team Round 2 submission not found"));

        PhaseSubmissionFile file = fileRepository.findByIdAndSubmissionId(fileId, submission.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Uploaded submission file not found"));

        if (file.getUploadStatus() != SubmissionFileUploadStatus.UPLOADED || file.getDriveFileId() == null) {
            throw new QuizDomainException("File is not completed or available in Google Drive");
        }

        InputStream stream = googleDriveClient.openDownloadStream(file.getDriveFileId());
        String contentType = file.getDetectedMimeType() != null && !file.getDetectedMimeType().isBlank()
            ? file.getDetectedMimeType()
            : "application/octet-stream";
        boolean previewable = fileValidationService.isPreviewable(file.getFileExtension(), contentType);

        return new AuthorizedDownloadStream(
            file.getSanitizedFilename(),
            contentType,
            file.getUploadedSizeBytes() != null ? file.getUploadedSizeBytes() : file.getExpectedSizeBytes(),
            previewable,
            stream
        );
    }

    @Transactional(readOnly = true)
    public TeamZipDescriptor prepareTeamFilesZip(UUID teamId) {
        CompetitionPhase round2 = getRound2PhaseOrThrow();
        Team team = teamRepository.findById(teamId)
            .orElseThrow(() -> new ResourceNotFoundException("Team not found"));
        PhaseSubmission submission = submissionRepository
            .findByPhaseIdAndTeamId(round2.getId(), teamId)
            .orElseThrow(() -> new ResourceNotFoundException("Team Round 2 submission not found"));

        List<PhaseSubmissionFile> files = fileRepository.findBySubmissionIdAndUploadStatusInOrderByCreatedAtAsc(
            submission.getId(),
            List.of(SubmissionFileUploadStatus.UPLOADED)
        );
        if (files.isEmpty()) {
            throw new QuizDomainException("No uploaded files found for team " + team.getTeamRegistrationId());
        }

        String filename = team.getTeamRegistrationId() + "-round2-submission.zip";
        return new TeamZipDescriptor(filename, files);
    }

    public void streamTeamFilesZip(List<PhaseSubmissionFile> files, OutputStream outputStream) throws IOException {
        Set<String> usedNames = new HashSet<>();
        try (ZipOutputStream zipOut = new ZipOutputStream(outputStream)) {
            byte[] buffer = new byte[8192];
            int index = 1;
            for (PhaseSubmissionFile file : files) {
                if (file.getDriveFileId() == null) {
                    continue;
                }
                String entryName = file.getSanitizedFilename();
                if (!usedNames.add(entryName)) {
                    entryName = index + "_" + entryName;
                    usedNames.add(entryName);
                }
                index++;

                zipOut.putNextEntry(new ZipEntry(entryName));
                try (InputStream driveStream = googleDriveClient.openDownloadStream(file.getDriveFileId())) {
                    int read;
                    while ((read = driveStream.read(buffer)) != -1) {
                        zipOut.write(buffer, 0, read);
                    }
                }
                zipOut.closeEntry();
            }
            zipOut.finish();
        }
    }

    @Transactional(readOnly = true)
    public AdminTeamMonitoringService.ExportWorkbookResult exportRound3ShortlistedTeams() {
        CompetitionPhase round2 = getRound2PhaseOrThrow();
        Map<UUID, TeamPhaseStatus> round2Statuses = loadStatusesByPhase(round2.getId());
        Map<UUID, TeamPhaseStatus> round3Statuses = phaseRepository.findByPhaseCode(PhaseCode.ROUND_3)
            .map(p -> loadStatusesByPhase(p.getId()))
            .orElseGet(Map::of);
        Map<UUID, List<Participant>> participantsByTeam = loadParticipantsByTeam();
        Map<UUID, PhaseSubmission> submissionsByTeam = submissionRepository
            .findByPhaseIdOrderByUpdatedAtDesc(round2.getId()).stream()
            .collect(Collectors.toMap(s -> s.getTeam().getId(), s -> s, (a, b) -> a));

        List<Team> shortlistedTeams = teamRepository.findAllByOrderByTeamRegistrationIdAsc().stream()
            .filter(team -> {
                TeamPhaseStatus r2 = round2Statuses.get(team.getId());
                TeamPhaseStatus r3 = round3Statuses.get(team.getId());
                return (r2 != null && (r2.isShortlistedForNextRound()
                        || r2.getEligibilityStatus() == TeamPhaseEligibilityStatus.SHORTLISTED))
                    || (r3 != null && r3.getEligibilityStatus().canParticipateInPhase());
            })
            .toList();

        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("Round 3 Shortlisted Teams");
            CellStyle headerStyle = createHeaderStyle(workbook);

            Row headerRow = sheet.createRow(0);
            for (int col = 0; col < SHORTLIST_EXPORT_HEADERS.size(); col++) {
                Cell cell = headerRow.createCell(col);
                cell.setCellValue(SHORTLIST_EXPORT_HEADERS.get(col));
                cell.setCellStyle(headerStyle);
                sheet.setColumnWidth(col, SHORTLIST_EXPORT_WIDTHS[col]);
            }
            sheet.createFreezePane(0, 1);

            int rowIdx = 1;
            int serial = 1;
            for (Team team : shortlistedTeams) {
                Row row = sheet.createRow(rowIdx++);
                List<Participant> roster = participantsByTeam.getOrDefault(team.getId(), List.of());
                Participant leader = findLeader(roster);
                TeamPhaseStatus r2Status = round2Statuses.get(team.getId());
                PhaseSubmission submission = submissionsByTeam.get(team.getId());

                String leaderName = leader != null ? safeString(leader.getFullName()) : "";
                String leaderContact = leader != null
                    ? formatLeaderContact(leader.getPhone(), leader.getEmail())
                    : "";
                String membersList = safeString(roster.stream()
                    .map(p -> p.getFullName() + " (" + p.getRole().name() + ")")
                    .collect(Collectors.joining(", ")));

                BigDecimal evalScore = submission != null && submission.getEvaluationScore() != null
                    ? submission.getEvaluationScore()
                    : (r2Status != null ? r2Status.getEvaluationScore() : null);
                String shortlistStatus = safeString(r2Status != null ? r2Status.getEligibilityStatus().name() : "SHORTLISTED");
                String adminRemarks = r2Status != null && r2Status.getAdminRemarks() != null
                    ? r2Status.getAdminRemarks()
                    : (submission != null ? submission.getEvaluationRemarks() : "");

                row.createCell(0).setCellValue(serial++);
                row.createCell(1).setCellValue(safeString(team.getTeamRegistrationId()));
                row.createCell(2).setCellValue(safeString(team.getTeamName()));
                row.createCell(3).setCellValue(safeString(team.getCollegeName()));
                row.createCell(4).setCellValue(safeString(leaderName));
                row.createCell(5).setCellValue(safeString(leaderContact));
                row.createCell(6).setCellValue(membersList);
                if (evalScore != null) {
                    row.createCell(7).setCellValue(evalScore.doubleValue());
                } else {
                    row.createCell(7).setCellValue("");
                }
                row.createCell(8).setCellValue(shortlistStatus);
                row.createCell(9).setCellValue(safeString(adminRemarks));
            }

            int lastRowIdx = Math.max(0, rowIdx - 1);
            sheet.setAutoFilter(new CellRangeAddress(0, lastRowIdx, 0, SHORTLIST_EXPORT_HEADERS.size() - 1));

            workbook.write(output);
            return new AdminTeamMonitoringService.ExportWorkbookResult(
                output.toByteArray(),
                SHORTLIST_EXPORT_FILENAME
            );
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to generate Round 3 shortlisted Excel export", ex);
        }
    }

    private CompetitionPhase getRound2PhaseOrThrow() {
        return phaseRepository.findByPhaseCode(PhaseCode.ROUND_2)
            .orElseThrow(() -> new ResourceNotFoundException("Competition phase ROUND_2 is not configured"));
    }

    private void assertTeamEligibleForRound2(Team team, CompetitionPhase round2) {
        TeamPhaseStatus r2Status = teamPhaseStatusRepository.findByTeamIdAndPhaseId(team.getId(), round2.getId()).orElse(null);
        TeamPhaseStatus r1Status = teamPhaseStatusRepository.findByTeamIdAndPhasePhaseCode(team.getId(), PhaseCode.ROUND_1).orElse(null);
        if (!teamScoringAndShortlistService.isTeamEligibleForRound2(r1Status, r2Status)) {
            throw new QuizDomainException("Team " + team.getTeamRegistrationId() + " is not shortlisted for Round 2");
        }
    }

    private PhaseEvaluationCriteriaVersion ensureActiveCriteriaVersion(CompetitionPhase round2) {
        Optional<PhaseEvaluationCriteriaVersion> active = criteriaVersionRepository
            .findFirstByPhaseIdAndActiveTrueOrderByVersionNumberDesc(round2.getId());
        if (active.isPresent()) {
            return active.get();
        }

        // Seed proposed default rubric when running on clean test schema without SQL seeds
        PhaseEvaluationCriteriaVersion version = new PhaseEvaluationCriteriaVersion();
        version.setPhase(round2);
        version.setVersionNumber(1);
        version.setActive(true);
        version.setProposedDefault(true);
        version.setTotalWeight(ONE_HUNDRED);
        version.setNotes("Proposed default evaluation criteria subject to organizing committee approval.");
        PhaseEvaluationCriteriaVersion savedVersion = criteriaVersionRepository.saveAndFlush(version);

        List<DefaultCriterionSeed> defaults = List.of(
            new DefaultCriterionSeed(1, "Problem Understanding", "Clarity of problem identification, engineering context, and constraints analysis.", "15.00"),
            new DefaultCriterionSeed(2, "Innovation & Originality", "Novelty of the engineering concept and creative problem-solving approach.", "20.00"),
            new DefaultCriterionSeed(3, "Engineering Design", "Quality of conceptual sketches, engineering drawings, CAD models, and working principle.", "20.00"),
            new DefaultCriterionSeed(4, "Technical Feasibility", "Practical applicability, material/component selection, and manufacturability.", "15.00"),
            new DefaultCriterionSeed(5, "Simulation & Analysis", "Analytical justification, expected performance metrics, and engineering calculations.", "20.00"),
            new DefaultCriterionSeed(6, "Presentation & Demonstration", "Clarity, structure, and completeness of technical documentation and visual artifacts.", "10.00")
        );

        for (DefaultCriterionSeed seed : defaults) {
            PhaseEvaluationCriteriaItem item = new PhaseEvaluationCriteriaItem();
            item.setCriteriaVersion(savedVersion);
            item.setDisplayOrder(seed.order());
            item.setName(seed.name());
            item.setDescription(seed.description());
            item.setWeightPercent(new BigDecimal(seed.weight()));
            item.setMaxScore(new BigDecimal(seed.weight()));
            criteriaItemRepository.save(item);
        }
        criteriaItemRepository.flush();
        return savedVersion;
    }

    private EvaluationCriteriaVersionDto toCriteriaDto(PhaseEvaluationCriteriaVersion version) {
        List<CriterionItemDto> itemDtos = criteriaItemRepository
            .findByCriteriaVersionIdOrderByDisplayOrderAsc(version.getId()).stream()
            .map(i -> new CriterionItemDto(
                i.getId(),
                i.getDisplayOrder(),
                i.getName(),
                i.getDescription(),
                i.getWeightPercent(),
                i.getMaxScore()
            ))
            .toList();

        return new EvaluationCriteriaVersionDto(
            version.getId(),
            version.getVersionNumber(),
            version.isActive(),
            version.isProposedDefault(),
            version.getTotalWeight(),
            version.getNotes(),
            version.getCreatedByAdmin() != null ? version.getCreatedByAdmin().getUsername() : "SYSTEM_DEFAULT",
            version.getCreatedAt(),
            itemDtos
        );
    }

    private SubmissionEvaluationDto toEvaluationDto(PhaseSubmissionEvaluation entity) {
        List<CriterionScoreSnapshotDto> scores = parseSnapshotsJson(entity.getCriterionScoresJson());
        return new SubmissionEvaluationDto(
            entity.getId(),
            entity.getCriteriaVersion().getId(),
            entity.getCriteriaVersion().getVersionNumber(),
            entity.getEvaluationStatus(),
            entity.getTotalWeightedScore(),
            entity.getRemarks(),
            entity.getEvaluatedByAdmin() != null ? entity.getEvaluatedByAdmin().getUsername() : "",
            entity.getFinalizedAt(),
            entity.getCreatedAt(),
            entity.getUpdatedAt(),
            scores
        );
    }

    private AdminRound2FileDto toAdminFileDto(PhaseSubmissionFile file) {
        String contentType = file.getDetectedMimeType() != null && !file.getDetectedMimeType().isBlank()
            ? file.getDetectedMimeType()
            : file.getDeclaredMimeType();
        return new AdminRound2FileDto(
            file.getId(),
            file.getOriginalFilename(),
            file.getSanitizedFilename(),
            file.getFileExtension(),
            file.getDeclaredMimeType(),
            file.getDetectedMimeType(),
            file.getExpectedSizeBytes(),
            file.getUploadedSizeBytes(),
            file.getSha256Checksum(),
            false,
            file.getUploadStatus(),
            file.getDriveFileId(),
            file.getDriveMd5Checksum(),
            file.getUploadedByParticipant() != null ? file.getUploadedByParticipant().getFullName() : "",
            file.getUploadInitializedAt(),
            file.getUploadedAt(),
            fileValidationService.isPreviewable(file.getFileExtension(), contentType)
        );
    }

    private AdminShortlistDecisionResponse.PhaseStatusDto toPhaseStatusDto(TeamPhaseStatus status) {
        return new AdminShortlistDecisionResponse.PhaseStatusDto(
            status.getPhase().getId(),
            status.getPhase().getPhaseCode(),
            status.getEligibilityStatus(),
            status.isShortlistedForNextRound(),
            status.getEvaluationScore(),
            status.getAdminRemarks(),
            status.getDecidedAt()
        );
    }

    private AdminShortlistHistoryEntryDto toShortlistHistoryDto(PhaseShortlistDecision entry, Team team) {
        return new AdminShortlistHistoryEntryDto(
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
        );
    }

    private Map<UUID, List<Participant>> loadParticipantsByTeam() {
        Map<UUID, List<Participant>> map = new HashMap<>();
        for (Participant participant : participantRepository.findAllByOrderByRoleAscFullNameAsc()) {
            map.computeIfAbsent(participant.getTeam().getId(), ignored -> new ArrayList<>()).add(participant);
        }
        return map;
    }

    private Map<UUID, TeamPhaseStatus> loadStatusesByPhase(UUID phaseId) {
        return teamPhaseStatusRepository.findByPhaseId(phaseId).stream()
            .collect(Collectors.toMap(tps -> tps.getTeam().getId(), tps -> tps, (a, b) -> a));
    }

    private Participant findLeader(List<Participant> roster) {
        return roster.stream()
            .filter(p -> p.getRole() == ParticipantRole.LEADER)
            .findFirst()
            .orElse(null);
    }

    private Admin resolveAdmin(AuthenticatedUser user) {
        if (user == null || user.id() == null || !"ADMIN".equals(user.accountType())) {
            throw new InvalidCredentialsException("Admin authentication required");
        }
        return adminRepository.findById(user.id())
            .filter(Admin::isActive)
            .orElseThrow(() -> new InvalidCredentialsException("Authenticated admin account is unavailable"));
    }

    private String writeSnapshotsJson(List<CriterionScoreSnapshotDto> snapshots) {
        try {
            return objectMapper.writeValueAsString(snapshots);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to serialize evaluation criterion scores", ex);
        }
    }

    private List<CriterionScoreSnapshotDto> parseSnapshotsJson(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<CriterionScoreSnapshotDto>>() {
            });
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to deserialize evaluation criterion scores", ex);
        }
    }

    private static CellStyle createHeaderStyle(XSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    private static String formatLeaderContact(String phone, String email) {
        String p = safeString(phone);
        String e = safeString(email);
        if (!p.isEmpty() && !e.isEmpty()) {
            return p + " | " + e;
        }
        return !p.isEmpty() ? p : e;
    }

    private static String normalizeFilterWithMaxLength(String raw, String fieldLabel) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_FILTER_LENGTH) {
            throw new QuizDomainException(fieldLabel + " must not exceed " + MAX_FILTER_LENGTH + " characters");
        }
        return trimmed;
    }

    private static long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String safeString(String value) {
        if (value == null) {
            return "";
        }
        if (!value.isEmpty()) {
            char first = value.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                return "'" + value;
            }
        }
        return value;
    }

    private record DefaultCriterionSeed(int order, String name, String description, String weight) {
    }

    public record TeamZipDescriptor(String filename, List<PhaseSubmissionFile> files) {
    }
}
