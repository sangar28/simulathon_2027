package com.simulathon.service;

import com.simulathon.dto.AdminPhaseUpsertRequest;
import com.simulathon.dto.AdminQuizCreateRequest;
import com.simulathon.dto.AdminQuizQuestionResponse;
import com.simulathon.dto.AdminQuizResponse;
import com.simulathon.dto.AdminQuizUpdateRequest;
import com.simulathon.entity.Admin;
import com.simulathon.entity.CompetitionPhase;
import com.simulathon.entity.ExamViolationPolicy;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.Quiz;
import com.simulathon.entity.QuizImport;
import com.simulathon.entity.QuizQuestion;
import com.simulathon.entity.QuizQuestionOption;
import com.simulathon.entity.QuizStatus;
import com.simulathon.exception.InvalidCredentialsException;
import com.simulathon.exception.QuizConflictException;
import com.simulathon.exception.QuizDomainException;
import com.simulathon.exception.ResourceNotFoundException;
import com.simulathon.repository.AdminRepository;
import com.simulathon.repository.CompetitionPhaseRepository;
import com.simulathon.repository.QuizAttemptRepository;
import com.simulathon.repository.QuizImportRepository;
import com.simulathon.repository.QuizQuestionRepository;
import com.simulathon.repository.QuizRepository;
import com.simulathon.repository.TeamQuizResultRepository;
import com.simulathon.security.AuthenticatedUser;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service layer for admin competition phase scheduling, Round 1 quiz configuration,
 * and quiz question lifecycle management.
 */
@Service
public class AdminQuizManagementService {

    private static final Logger log = LoggerFactory.getLogger(AdminQuizManagementService.class);

    private final CompetitionPhaseRepository phaseRepository;
    private final QuizRepository quizRepository;
    private final QuizQuestionRepository questionRepository;
    private final QuizImportRepository quizImportRepository;
    private final QuizAttemptRepository attemptRepository;
    private final TeamQuizResultRepository teamQuizResultRepository;
    private final AdminRepository adminRepository;
    private final CompetitionScheduleDomainService scheduleDomainService;
    private final TeamScoringAndShortlistService teamScoringAndShortlistService;
    private final Clock utcClock;

    public AdminQuizManagementService(
        CompetitionPhaseRepository phaseRepository,
        QuizRepository quizRepository,
        QuizQuestionRepository questionRepository,
        QuizImportRepository quizImportRepository,
        QuizAttemptRepository attemptRepository,
        TeamQuizResultRepository teamQuizResultRepository,
        AdminRepository adminRepository,
        CompetitionScheduleDomainService scheduleDomainService,
        TeamScoringAndShortlistService teamScoringAndShortlistService,
        Clock utcClock
    ) {
        this.phaseRepository = phaseRepository;
        this.quizRepository = quizRepository;
        this.questionRepository = questionRepository;
        this.quizImportRepository = quizImportRepository;
        this.attemptRepository = attemptRepository;
        this.teamQuizResultRepository = teamQuizResultRepository;
        this.adminRepository = adminRepository;
        this.scheduleDomainService = scheduleDomainService;
        this.teamScoringAndShortlistService = teamScoringAndShortlistService;
        this.utcClock = utcClock;
    }

    @Transactional(readOnly = true)
    public List<AdminPhaseUpsertRequest.Response> listPhases() {
        return phaseRepository.findAllByOrderByDisplayOrderAsc().stream()
            .map(this::toPhaseResponse)
            .toList();
    }

    @Transactional
    public AdminPhaseUpsertRequest.Response upsertPhase(
        PhaseCode phaseCode,
        AdminPhaseUpsertRequest request,
        AuthenticatedUser adminUser
    ) {
        Admin admin = resolveAdmin(adminUser);
        CompetitionPhase phase = phaseRepository.findByPhaseCode(phaseCode)
            .orElseGet(() -> {
                CompetitionPhase created = new CompetitionPhase();
                created.setPhaseCode(phaseCode);
                created.setDisplayOrder(phaseCode.getDefaultOrder());
                created.setCreatedByAdmin(admin);
                return created;
            });

        phase.setTitle(request.title().trim());
        phase.setDescription(request.description());
        phase.setInstructions(request.instructions());
        phase.setTimezone(
            request.timezone() != null && !request.timezone().isBlank()
                ? request.timezone().trim()
                : "Asia/Kolkata"
        );
        phase.setStartAt(request.startAt());
        phase.setEndAt(request.endAt());
        phase.setStatus(request.status());
        phase.setEnabled(request.enabled() != null ? request.enabled() : true);
        phase.setProblemStatementTitle(request.problemStatementTitle());
        phase.setProblemStatementContent(request.problemStatementContent());
        phase.setProblemStatementPublishedAt(request.problemStatementPublishedAt());
        phase.setSubmissionOpenAt(request.submissionOpenAt());
        phase.setSubmissionDeadlineAt(request.submissionDeadlineAt());
        phase.setEventDate(request.eventDate());
        phase.setReportingTime(request.reportingTime());
        phase.setEventStartTime(request.eventStartTime());
        phase.setEventEndTime(request.eventEndTime());
        phase.setVenue(request.venue());
        phase.setUpdatedByAdmin(admin);

        scheduleDomainService.validatePhaseSchedule(phase);
        CompetitionPhase saved = phaseRepository.saveAndFlush(phase);
        log.info("Admin {} updated phase {}", admin.getId(), saved.getPhaseCode());
        return toPhaseResponse(saved);
    }

    @Transactional
    public AdminQuizResponse createQuiz(AdminQuizCreateRequest request, AuthenticatedUser adminUser) {
        Admin admin = resolveAdmin(adminUser);
        CompetitionPhase phase = resolvePhaseForQuizCreation(request);

        Quiz quiz = new Quiz();
        quiz.setPhase(phase);
        quiz.setTitle(request.title());
        quiz.setDescription(request.description());
        quiz.setInstructions(request.instructions());
        quiz.setStatus(request.status() != null ? request.status() : QuizStatus.DRAFT);
        quiz.setDurationMinutes(request.durationMinutes());
        quiz.setOpenAt(request.openAt());
        quiz.setCloseAt(request.closeAt());
        quiz.setTotalMarks(request.totalMarks());
        quiz.setDefaultMarksPerQuestion(request.defaultMarksPerQuestion());
        quiz.setQualifyingMark(request.qualifyingMark() != null ? request.qualifyingMark() : BigDecimal.ZERO);

        boolean negEnabled = Boolean.TRUE.equals(request.negativeMarkingEnabled());
        quiz.setNegativeMarkingEnabled(negEnabled);
        quiz.setDefaultNegativeMarks(
            request.defaultNegativeMarks() != null ? request.defaultNegativeMarks() : BigDecimal.ZERO
        );
        quiz.setMaxAttempts(request.maxAttempts() != null ? request.maxAttempts() : 1);
        quiz.setRandomizeQuestions(request.randomizeQuestions() == null || request.randomizeQuestions());
        quiz.setRandomizeOptions(request.randomizeOptions() == null || request.randomizeOptions());
        quiz.setZeroForUnanswered(request.zeroForUnanswered() == null || request.zeroForUnanswered());
        quiz.setResultsVisibleImmediately(Boolean.TRUE.equals(request.resultsVisibleImmediately()));
        quiz.setResultsPublished(false);
        quiz.setFullscreenRequired(request.fullscreenRequired() == null || request.fullscreenRequired());
        quiz.setTabSwitchWarningsEnabled(
            request.tabSwitchWarningsEnabled() == null || request.tabSwitchWarningsEnabled()
        );
        quiz.setMaxPermittedViolations(
            request.maxPermittedViolations() != null ? request.maxPermittedViolations() : 5
        );
        quiz.setViolationResponsePolicy(
            request.violationResponsePolicy() != null
                ? request.violationResponsePolicy()
                : ExamViolationPolicy.FLAG_FOR_REVIEW
        );
        quiz.setCreatedByAdmin(admin);
        quiz.setUpdatedByAdmin(admin);

        scheduleDomainService.validateQuizConfiguration(quiz);
        Quiz saved = quizRepository.saveAndFlush(quiz);
        log.info("Admin {} created quiz {} under phase {}", admin.getId(), saved.getId(), phase.getPhaseCode());
        return toQuizResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<AdminQuizResponse> listQuizzes(PhaseCode phaseCode) {
        List<Quiz> quizzes = phaseCode != null
            ? quizRepository.findByPhasePhaseCodeOrderByCreatedAtDesc(phaseCode)
            : quizRepository.findAll().stream()
                .sorted(Comparator.comparing(Quiz::getCreatedAt).reversed())
                .toList();
        return quizzes.stream().map(this::toQuizResponse).toList();
    }

    @Transactional(readOnly = true)
    public AdminQuizResponse getQuiz(UUID quizId) {
        Quiz quiz = findQuizOrThrow(quizId);
        return toQuizResponse(quiz);
    }

    @Transactional
    public AdminQuizResponse updateQuiz(
        UUID quizId,
        AdminQuizUpdateRequest request,
        AuthenticatedUser adminUser
    ) {
        Admin admin = resolveAdmin(adminUser);
        Quiz quiz = findQuizOrThrow(quizId);
        long existingAttempts = attemptRepository.countByQuizId(quizId);
        BigDecimal previousQualifyingMark = quiz.getQualifyingMark();

        if (existingAttempts > 0) {
            validateSafeUpdateWithExistingAttempts(quiz, request);
        }

        quiz.setTitle(request.title());
        quiz.setDescription(request.description());
        quiz.setInstructions(request.instructions());
        quiz.setStatus(request.status());
        quiz.setDurationMinutes(request.durationMinutes());
        quiz.setOpenAt(request.openAt());
        quiz.setCloseAt(request.closeAt());
        quiz.setTotalMarks(request.totalMarks());
        quiz.setDefaultMarksPerQuestion(request.defaultMarksPerQuestion());
        quiz.setQualifyingMark(request.qualifyingMark());
        quiz.setNegativeMarkingEnabled(request.negativeMarkingEnabled());
        quiz.setDefaultNegativeMarks(request.defaultNegativeMarks());
        quiz.setMaxAttempts(request.maxAttempts());
        quiz.setRandomizeQuestions(request.randomizeQuestions());
        quiz.setRandomizeOptions(request.randomizeOptions());
        quiz.setZeroForUnanswered(request.zeroForUnanswered());
        quiz.setResultsVisibleImmediately(request.resultsVisibleImmediately());

        if (request.resultsPublished() != null) {
            boolean publish = request.resultsPublished();
            if (publish && !quiz.isResultsPublished()) {
                quiz.setResultsPublishedAt(OffsetDateTime.now(utcClock));
            } else if (!publish) {
                quiz.setResultsPublishedAt(null);
            }
            quiz.setResultsPublished(publish);
        }
        if (request.fullscreenRequired() != null) {
            quiz.setFullscreenRequired(request.fullscreenRequired());
        }
        if (request.tabSwitchWarningsEnabled() != null) {
            quiz.setTabSwitchWarningsEnabled(request.tabSwitchWarningsEnabled());
        }
        if (request.maxPermittedViolations() != null) {
            quiz.setMaxPermittedViolations(request.maxPermittedViolations());
        }
        if (request.violationResponsePolicy() != null) {
            quiz.setViolationResponsePolicy(request.violationResponsePolicy());
        }
        quiz.setUpdatedByAdmin(admin);

        scheduleDomainService.validateQuizConfiguration(quiz);
        Quiz saved = quizRepository.saveAndFlush(quiz);
        if (previousQualifyingMark == null
            || previousQualifyingMark.compareTo(saved.getQualifyingMark()) != 0) {
            int updatedResults = teamScoringAndShortlistService.recalculateResultsForQuiz(saved);
            log.info(
                "Recalculated {} team quiz result(s) after qualifyingMark change on quiz {}",
                updatedResults,
                saved.getId()
            );
        }
        log.info("Admin {} updated quiz {}", admin.getId(), saved.getId());
        return toQuizResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<AdminQuizQuestionResponse> listQuestions(UUID quizId) {
        findQuizOrThrow(quizId);
        return questionRepository.findByQuizIdOrderByQuestionOrderAsc(quizId).stream()
            .map(this::toQuestionResponse)
            .toList();
    }

    @Transactional
    public void deleteQuestion(UUID quizId, UUID questionId, AuthenticatedUser adminUser) {
        Admin admin = resolveAdmin(adminUser);
        findQuizOrThrow(quizId);

        if (attemptRepository.countByQuizId(quizId) > 0) {
            throw new QuizConflictException(
                "Cannot delete questions after participant attempts have already started"
            );
        }

        QuizQuestion question = questionRepository.findByIdAndQuizId(questionId, quizId)
            .orElseThrow(() -> new ResourceNotFoundException("Quiz question not found"));

        questionRepository.delete(question);
        questionRepository.flush();
        log.info("Admin {} deleted question {} from quiz {}", admin.getId(), questionId, quizId);
    }

    @Transactional
    public void deleteQuiz(UUID quizId, AuthenticatedUser adminUser) {
        Admin admin = resolveAdmin(adminUser);
        Quiz quiz = quizRepository.findByIdForUpdate(quizId)
            .orElseThrow(() -> new ResourceNotFoundException("Quiz not found"));

        long attemptCount = attemptRepository.countByQuizId(quizId);
        long resultCount = teamQuizResultRepository.countByQuizId(quizId);
        if (attemptCount > 0 || resultCount > 0) {
            throw new QuizConflictException(
                "Cannot delete quiz because participant attempts or evaluation results already exist. Set quiz status to ARCHIVED instead."
            );
        }

        List<QuizQuestion> questions = questionRepository.findByQuizIdOrderByQuestionOrderAsc(quizId);
        if (!questions.isEmpty()) {
            questionRepository.deleteAll(questions);
            questionRepository.flush();
        }

        List<QuizImport> imports = quizImportRepository.findByQuizIdOrderByCreatedAtDesc(quizId);
        if (!imports.isEmpty()) {
            quizImportRepository.deleteAll(imports);
            quizImportRepository.flush();
        }

        PhaseCode phaseCode = quiz.getPhase() != null ? quiz.getPhase().getPhaseCode() : null;
        quizRepository.delete(quiz);
        quizRepository.flush();

        log.info(
            "AUDIT quiz_deleted quizId={} phaseCode={} deletedByAdminId={} deletedQuestions={} deletedImports={}",
            quizId,
            phaseCode,
            admin.getId(),
            questions.size(),
            imports.size()
        );
    }

    private void validateSafeUpdateWithExistingAttempts(Quiz existing, AdminQuizUpdateRequest request) {
        if (existing.getDurationMinutes() != request.durationMinutes()) {
            throw new QuizConflictException(
                "Cannot change quiz duration once participant attempts already exist"
            );
        }
        if (!existing.getOpenAt().isEqual(request.openAt())) {
            throw new QuizConflictException(
                "Cannot change quiz opening time once participant attempts already exist"
            );
        }
        if (request.closeAt().isBefore(existing.getCloseAt())) {
            throw new QuizConflictException(
                "Cannot shorten quiz closing time once participant attempts already exist"
            );
        }
        if (existing.getTotalMarks().compareTo(request.totalMarks()) != 0
            || existing.getDefaultMarksPerQuestion().compareTo(request.defaultMarksPerQuestion()) != 0
            || existing.isNegativeMarkingEnabled() != request.negativeMarkingEnabled()
            || existing.getDefaultNegativeMarks().compareTo(request.defaultNegativeMarks()) != 0
            || existing.isZeroForUnanswered() != request.zeroForUnanswered()) {
            throw new QuizConflictException(
                "Cannot modify quiz scoring rules once participant attempts already exist"
            );
        }
        int highestAttemptNumber = attemptRepository.findMaxAttemptNumberByQuizId(existing.getId());
        if (request.maxAttempts() < highestAttemptNumber) {
            throw new QuizConflictException(
                "Cannot reduce maxAttempts below already-recorded participant attempts (" + highestAttemptNumber + ")"
            );
        }
        if (request.status() == QuizStatus.DRAFT) {
            throw new QuizConflictException(
                "Cannot revert quiz to DRAFT status once participant attempts exist"
            );
        }
    }

    private CompetitionPhase resolvePhaseForQuizCreation(AdminQuizCreateRequest request) {
        if (request.phaseId() != null) {
            CompetitionPhase phase = phaseRepository.findById(request.phaseId())
                .orElseThrow(() -> new ResourceNotFoundException("Competition phase not found"));
            if (request.phaseCode() != null && phase.getPhaseCode() != request.phaseCode()) {
                throw new QuizDomainException("phaseId does not match supplied phaseCode");
            }
            return phase;
        }
        PhaseCode targetCode = request.phaseCode() != null ? request.phaseCode() : PhaseCode.ROUND_1;
        return phaseRepository.findByPhaseCode(targetCode)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Competition phase " + targetCode + " is not configured yet"
            ));
    }

    private Quiz findQuizOrThrow(UUID quizId) {
        return quizRepository.findById(quizId)
            .orElseThrow(() -> new ResourceNotFoundException("Quiz not found"));
    }

    private Admin resolveAdmin(AuthenticatedUser user) {
        if (user == null || user.id() == null || !"ADMIN".equals(user.accountType())) {
            throw new InvalidCredentialsException("Admin authentication required");
        }
        return adminRepository.findById(user.id())
            .filter(Admin::isActive)
            .orElseThrow(() -> new InvalidCredentialsException("Authenticated admin account is unavailable"));
    }

    private AdminPhaseUpsertRequest.Response toPhaseResponse(CompetitionPhase phase) {
        return new AdminPhaseUpsertRequest.Response(
            phase.getId(),
            phase.getPhaseCode(),
            phase.getDisplayOrder(),
            phase.getTitle(),
            phase.getDescription(),
            phase.getInstructions(),
            phase.getTimezone(),
            phase.getStartAt(),
            phase.getEndAt(),
            phase.getStatus(),
            phase.isEnabled(),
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
            phase.getCreatedAt(),
            phase.getUpdatedAt()
        );
    }

    private AdminQuizResponse toQuizResponse(Quiz quiz) {
        long activeQuestions = questionRepository.countByQuizIdAndActiveTrue(quiz.getId());
        long attemptCount = attemptRepository.countByQuizId(quiz.getId());
        return new AdminQuizResponse(
            quiz.getId(),
            quiz.getPhase().getId(),
            quiz.getPhase().getPhaseCode(),
            quiz.getPhase().getTitle(),
            quiz.getTitle(),
            quiz.getDescription(),
            quiz.getInstructions(),
            quiz.getStatus(),
            quiz.getDurationMinutes(),
            quiz.getOpenAt(),
            quiz.getCloseAt(),
            quiz.getTotalMarks(),
            quiz.getDefaultMarksPerQuestion(),
            quiz.getQualifyingMark(),
            quiz.isNegativeMarkingEnabled(),
            quiz.getDefaultNegativeMarks(),
            quiz.getMaxAttempts(),
            quiz.isRandomizeQuestions(),
            quiz.isRandomizeOptions(),
            quiz.isZeroForUnanswered(),
            quiz.isResultsVisibleImmediately(),
            quiz.isResultsPublished(),
            quiz.getResultsPublishedAt(),
            activeQuestions,
            attemptCount,
            quiz.getCreatedAt(),
            quiz.getUpdatedAt(),
            quiz.isFullscreenRequired(),
            quiz.isTabSwitchWarningsEnabled(),
            quiz.getMaxPermittedViolations(),
            quiz.getViolationResponsePolicy()
        );
    }

    private AdminQuizQuestionResponse toQuestionResponse(QuizQuestion question) {
        List<AdminQuizQuestionResponse.AdminQuizOptionDto> options = question.getOptions().stream()
            .sorted(Comparator.comparingInt(QuizQuestionOption::getOptionOrder))
            .map(option -> new AdminQuizQuestionResponse.AdminQuizOptionDto(
                option.getId(),
                option.getOptionLabel(),
                option.getOptionOrder(),
                option.getOptionText(),
                option.isCorrect()
            ))
            .toList();

        return new AdminQuizQuestionResponse(
            question.getId(),
            question.getQuiz().getId(),
            question.getQuizImport() != null ? question.getQuizImport().getId() : null,
            question.getQuestionOrder(),
            question.getCategory(),
            question.getQuestionType(),
            question.getQuestionText(),
            question.getMarks(),
            question.getNegativeMarks(),
            question.getExplanation(),
            question.isActive(),
            options,
            question.getCreatedAt(),
            question.getUpdatedAt()
        );
    }
}
