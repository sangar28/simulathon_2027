package com.simulathon.service;

import com.simulathon.config.QuizProperties;
import com.simulathon.dto.ParticipantAnswerSaveResponse;
import com.simulathon.dto.ParticipantQuizAttemptViewDto;
import com.simulathon.dto.ParticipantQuizQuestionDto;
import com.simulathon.dto.ParticipantQuizResultDto;
import com.simulathon.dto.ParticipantQuizSubmissionResponse;
import com.simulathon.dto.ParticipantQuizSummaryDto;
import com.simulathon.dto.ParticipantSecurityEventResponse;
import com.simulathon.dto.RecordSecurityEventRequest;
import com.simulathon.dto.SaveQuizAnswerRequest;
import com.simulathon.entity.CompetitionPhase;
import com.simulathon.entity.ExamViolationPolicy;
import com.simulathon.entity.OptionLabel;
import com.simulathon.entity.Participant;
import com.simulathon.entity.PhaseStatus;
import com.simulathon.entity.Quiz;
import com.simulathon.entity.QuizAttempt;
import com.simulathon.entity.QuizAttemptAnswer;
import com.simulathon.entity.QuizAttemptEvent;
import com.simulathon.entity.QuizAttemptEventType;
import com.simulathon.entity.QuizAttemptStatus;
import com.simulathon.entity.QuizEventSeverity;
import com.simulathon.entity.QuizQuestion;
import com.simulathon.entity.QuizQuestionOption;
import com.simulathon.entity.QuizStatus;
import com.simulathon.exception.InvalidCredentialsException;
import com.simulathon.exception.QuizAccessDeniedException;
import com.simulathon.exception.QuizConflictException;
import com.simulathon.exception.QuizDomainException;
import com.simulathon.exception.ResourceNotFoundException;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.QuizAttemptAnswerRepository;
import com.simulathon.repository.QuizAttemptEventRepository;
import com.simulathon.repository.QuizAttemptRepository;
import com.simulathon.repository.QuizQuestionOptionRepository;
import com.simulathon.repository.QuizQuestionRepository;
import com.simulathon.repository.QuizRepository;
import com.simulathon.security.AuthenticatedUser;
import com.simulathon.security.ExamEventRateLimiter;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Participant-facing Round 1 quiz workflow service handling availability,
 * eligibility, concurrent attempt start, randomized question delivery,
 * idempotent answer saving, manual/automatic submission, and score visibility.
 *
 * Lazy deadline checks are executed prior to acquiring pessimistic locks to avoid
 * lock-escalation conflicts with REQUIRES_NEW auto-submission transactions.
 */
@Service
public class ParticipantQuizService {

    private static final Logger log = LoggerFactory.getLogger(ParticipantQuizService.class);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String DEFAULT_OPTION_ORDER = "A,B,C,D";

    private final QuizRepository quizRepository;
    private final QuizQuestionRepository questionRepository;
    private final QuizQuestionOptionRepository optionRepository;
    private final QuizAttemptRepository attemptRepository;
    private final QuizAttemptAnswerRepository answerRepository;
    private final QuizAttemptEventRepository eventRepository;
    private final ParticipantRepository participantRepository;
    private final CompetitionScheduleDomainService scheduleDomainService;
    private final QuizQuestionDomainService questionDomainService;
    private final QuizAttemptGradingService gradingService;
    private final QuizAttemptExpiryService expiryService;
    private final TeamScoringAndShortlistService teamScoringAndShortlistService;
    private final ExamEventRateLimiter examEventRateLimiter;
    private final QuizProperties quizProperties;
    private final Clock utcClock;
    private final TransactionTemplate transactionTemplate;
    private final TransactionTemplate readOnlyTransaction;

    public ParticipantQuizService(
        QuizRepository quizRepository,
        QuizQuestionRepository questionRepository,
        QuizQuestionOptionRepository optionRepository,
        QuizAttemptRepository attemptRepository,
        QuizAttemptAnswerRepository answerRepository,
        QuizAttemptEventRepository eventRepository,
        ParticipantRepository participantRepository,
        CompetitionScheduleDomainService scheduleDomainService,
        QuizQuestionDomainService questionDomainService,
        QuizAttemptGradingService gradingService,
        QuizAttemptExpiryService expiryService,
        TeamScoringAndShortlistService teamScoringAndShortlistService,
        ExamEventRateLimiter examEventRateLimiter,
        QuizProperties quizProperties,
        Clock utcClock,
        PlatformTransactionManager transactionManager
    ) {
        this.quizRepository = quizRepository;
        this.questionRepository = questionRepository;
        this.optionRepository = optionRepository;
        this.attemptRepository = attemptRepository;
        this.answerRepository = answerRepository;
        this.eventRepository = eventRepository;
        this.participantRepository = participantRepository;
        this.scheduleDomainService = scheduleDomainService;
        this.questionDomainService = questionDomainService;
        this.gradingService = gradingService;
        this.expiryService = expiryService;
        this.teamScoringAndShortlistService = teamScoringAndShortlistService;
        this.examEventRateLimiter = examEventRateLimiter;
        this.quizProperties = quizProperties;
        this.utcClock = utcClock;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        TransactionTemplate readTemplate = new TransactionTemplate(transactionManager);
        readTemplate.setReadOnly(true);
        this.readOnlyTransaction = readTemplate;
    }

    public List<ParticipantQuizSummaryDto> listAvailableQuizzes(AuthenticatedUser user) {
        Participant participant = resolveParticipant(user);
        List<Quiz> visibleQuizzes = readOnlyTransaction.execute(status ->
            quizRepository.findAll().stream()
                .filter(this::isQuizVisibleToParticipants)
                .sorted(Comparator.comparing(Quiz::getOpenAt))
                .toList()
        );
        if (visibleQuizzes == null) {
            return List.of();
        }
        for (Quiz quiz : visibleQuizzes) {
            expireActiveAttemptIfOverdue(quiz.getId(), participant.getId());
        }
        OffsetDateTime now = OffsetDateTime.now(utcClock);
        return readOnlyTransaction.execute(status -> {
            Participant reloadedParticipant = resolveParticipant(user);
            return quizRepository.findAll().stream()
                .filter(this::isQuizVisibleToParticipants)
                .sorted(Comparator.comparing(Quiz::getOpenAt))
                .map(quiz -> buildQuizSummary(quiz, reloadedParticipant, now))
                .toList();
        });
    }

    public ParticipantQuizSummaryDto getQuizInfo(UUID quizId, AuthenticatedUser user) {
        Participant participant = resolveParticipant(user);
        readOnlyTransaction.executeWithoutResult(status -> findVisibleQuizOrThrow(quizId));
        expireActiveAttemptIfOverdue(quizId, participant.getId());
        OffsetDateTime now = OffsetDateTime.now(utcClock);
        return readOnlyTransaction.execute(status -> {
            Participant reloadedParticipant = resolveParticipant(user);
            Quiz quiz = findVisibleQuizOrThrow(quizId);
            return buildQuizSummary(quiz, reloadedParticipant, now);
        });
    }

    public ParticipantQuizAttemptViewDto startAttempt(
        UUID quizId,
        AuthenticatedUser user,
        String clientIp,
        String userAgent
    ) {
        Participant verifiedParticipant = resolveParticipant(user);
        expireActiveAttemptIfOverdue(quizId, verifiedParticipant.getId());

        return transactionTemplate.execute(status -> {
            // Serialize concurrent start requests for the same participant before row #1 exists
            Participant participant = participantRepository.findByIdForUpdate(verifiedParticipant.getId())
                .orElseThrow(() -> new InvalidCredentialsException("Authenticated participant account not found"));

            Quiz quiz = findVisibleQuizForUpdateOrThrow(quizId);
            if (!teamScoringAndShortlistService.isParticipantEligibleForPhase(
                participant.getId(),
                quiz.getPhase().getPhaseCode()
            )) {
                throw new QuizAccessDeniedException("Your team is not eligible to attempt this quiz");
            }

            OffsetDateTime now = OffsetDateTime.now(utcClock);
            OffsetDateTime deadlineAt = scheduleDomainService.computeInitialAttemptDeadline(quiz, now);

            List<QuizAttempt> existingAttempts = attemptRepository.findAllByQuizIdAndParticipantIdForUpdate(
                quiz.getId(),
                participant.getId()
            );
            Optional<QuizAttempt> activeAttempt = existingAttempts.stream()
                .filter(attempt -> attempt.getStatus() == QuizAttemptStatus.IN_PROGRESS)
                .findFirst();
            if (activeAttempt.isPresent()) {
                throw new QuizConflictException("An active quiz attempt is already in progress");
            }
            if (existingAttempts.size() >= quiz.getMaxAttempts()) {
                throw new QuizConflictException("Maximum number of quiz attempts reached");
            }

            List<QuizQuestion> activeQuestions =
                questionRepository.findByQuizIdAndActiveTrueOrderByQuestionOrderAsc(quiz.getId());
            if (activeQuestions.isEmpty()) {
                throw new QuizDomainException("Quiz has no active questions configured");
            }

            long seed = SECURE_RANDOM.nextLong();
            List<QuizQuestion> orderedQuestions = new ArrayList<>(activeQuestions);
            if (quiz.isRandomizeQuestions()) {
                Collections.shuffle(orderedQuestions, new Random(seed));
            }

            BigDecimal maxPossibleScore = orderedQuestions.stream()
                .map(QuizQuestion::getMarks)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

            int nextAttemptNumber =
                existingAttempts.isEmpty() ? 1 : existingAttempts.getFirst().getAttemptNumber() + 1;
            String safeIp = truncate(clientIp, 64);
            String safeUa = truncate(userAgent, 512);

            QuizAttempt attempt = new QuizAttempt();
            attempt.setQuiz(quiz);
            attempt.setParticipant(participant);
            attempt.setTeam(participant.getTeam());
            attempt.setAttemptNumber(nextAttemptNumber);
            attempt.setStatus(QuizAttemptStatus.IN_PROGRESS);
            attempt.setStartedAt(now);
            attempt.setDurationMinutesSnapshot(quiz.getDurationMinutes());
            attempt.setDeadlineAt(deadlineAt);
            attempt.setQuestionOrderSeed(seed);
            attempt.setTotalQuestions(orderedQuestions.size());
            attempt.setAnsweredCount(0);
            attempt.setMaxPossibleScore(maxPossibleScore);
            attempt.setStartIp(safeIp);
            attempt.setStartUserAgent(safeUa);
            attempt.setLastIp(safeIp);
            QuizAttempt savedAttempt = attemptRepository.saveAndFlush(attempt);

            List<QuizAttemptAnswer> answerSlots = new ArrayList<>(orderedQuestions.size());
            for (int i = 0; i < orderedQuestions.size(); i++) {
                QuizQuestion question = orderedQuestions.get(i);
                QuizAttemptAnswer slot = new QuizAttemptAnswer();
                slot.setAttempt(savedAttempt);
                slot.setQuestion(question);
                slot.setDisplayOrder(i + 1);
                slot.setOptionOrder(buildOptionOrder(quiz.isRandomizeOptions(), seed, question.getId()));
                answerSlots.add(slot);
            }
            answerRepository.saveAllAndFlush(answerSlots);

            QuizAttemptEvent startEvent = new QuizAttemptEvent();
            startEvent.setAttempt(savedAttempt);
            startEvent.setParticipant(participant);
            startEvent.setEventType(QuizAttemptEventType.ATTEMPT_STARTED);
            startEvent.setSeverity(QuizEventSeverity.INFO);
            startEvent.setEventDetails("Participant started attempt #" + nextAttemptNumber);
            startEvent.setIpAddress(safeIp);
            startEvent.setUserAgent(safeUa);
            eventRepository.save(startEvent);

            log.info("Participant {} started attempt {} for quiz {}", participant.getId(), savedAttempt.getId(), quizId);
            return buildAttemptView(savedAttempt);
        });
    }

    public ParticipantQuizAttemptViewDto getAttempt(UUID quizId, UUID attemptId, AuthenticatedUser user) {
        Participant participant = resolveParticipant(user);
        verifyAttemptOwnershipReadOnly(quizId, attemptId, participant.getId());
        expiryService.checkAndAutoSubmitIfExpired(attemptId);

        return readOnlyTransaction.execute(status -> {
            QuizAttempt attempt = findAttemptForQuizAndOwner(quizId, attemptId, participant.getId());
            return buildAttemptView(attempt);
        });
    }

    public ParticipantQuizAttemptViewDto getActiveAttempt(UUID quizId, AuthenticatedUser user) {
        Participant participant = resolveParticipant(user);
        UUID activeAttemptId = readOnlyTransaction.execute(status -> {
            findVisibleQuizOrThrow(quizId);
            return attemptRepository.findByQuizIdAndParticipantIdAndStatus(
                    quizId,
                    participant.getId(),
                    QuizAttemptStatus.IN_PROGRESS
                )
                .map(QuizAttempt::getId)
                .orElseThrow(() -> new ResourceNotFoundException("No active quiz attempt found"));
        });

        expiryService.checkAndAutoSubmitIfExpired(activeAttemptId);
        return readOnlyTransaction.execute(status -> {
            QuizAttempt attempt = findAttemptForQuizAndOwner(quizId, activeAttemptId, participant.getId());
            if (attempt.getStatus() != QuizAttemptStatus.IN_PROGRESS) {
                throw new ResourceNotFoundException("No active quiz attempt found");
            }
            return buildAttemptView(attempt);
        });
    }

    public ParticipantAnswerSaveResponse saveAnswer(
        UUID quizId,
        UUID attemptId,
        SaveQuizAnswerRequest request,
        AuthenticatedUser user,
        String clientIp,
        String userAgent
    ) {
        Participant participant = resolveParticipant(user);
        verifyAttemptOwnershipReadOnly(quizId, attemptId, participant.getId());

        // Trigger lazy expiry outside any outer row lock
        expiryService.checkAndAutoSubmitIfExpired(attemptId);

        AnswerSaveResult result = transactionTemplate.execute(status ->
            saveAnswerLocked(quizId, attemptId, request, participant.getId(), clientIp, userAgent)
        );
        if (result == null) {
            throw new IllegalStateException("Unexpected empty transaction result");
        }
        if (result.expiredDuringSave()) {
            expiryService.checkAndAutoSubmitIfExpired(attemptId);
            throw new QuizConflictException("Quiz attempt deadline has expired and was automatically submitted");
        }
        return result.response();
    }

    public ParticipantQuizSubmissionResponse submitAttempt(
        UUID quizId,
        UUID attemptId,
        AuthenticatedUser user,
        String clientIp,
        String userAgent
    ) {
        Participant participant = resolveParticipant(user);
        verifyAttemptOwnershipReadOnly(quizId, attemptId, participant.getId());

        // Trigger lazy expiry outside any outer row lock if deadline has passed
        expiryService.checkAndAutoSubmitIfExpired(attemptId);

        return transactionTemplate.execute(status -> {
            QuizAttempt attempt = attemptRepository.findByIdForUpdate(attemptId)
                .filter(a -> a.getQuiz().getId().equals(quizId))
                .orElseThrow(() -> new ResourceNotFoundException("Quiz attempt not found"));

            if (!attempt.getParticipant().getId().equals(participant.getId())) {
                throw new QuizAccessDeniedException("You do not have access to submit this quiz attempt");
            }
            if (attempt.getStatus().isCompleted()) {
                return toSubmissionResponse(attempt);
            }
            if (attempt.getStatus() != QuizAttemptStatus.IN_PROGRESS) {
                throw new QuizConflictException("Quiz attempt cannot be submitted from status " + attempt.getStatus());
            }

            OffsetDateTime now = OffsetDateTime.now(utcClock);
            if (scheduleDomainService.isAttemptExpired(attempt, now)) {
                QuizAttempt autoSubmitted = gradingService.gradeAndFinalizeAttempt(
                    attempt,
                    QuizAttemptStatus.AUTO_SUBMITTED,
                    true,
                    attempt.getDeadlineAt(),
                    QuizAttemptEventType.ATTEMPT_AUTO_SUBMITTED,
                    "Server auto-submitted expired attempt after deadline " + attempt.getDeadlineAt(),
                    truncate(clientIp, 64),
                    truncate(userAgent, 512)
                );
                return toSubmissionResponse(autoSubmitted);
            }

            QuizAttempt finalized = gradingService.gradeAndFinalizeAttempt(
                attempt,
                QuizAttemptStatus.SUBMITTED,
                false,
                now,
                QuizAttemptEventType.ATTEMPT_SUBMITTED,
                "Submitted manually by participant",
                truncate(clientIp, 64),
                truncate(userAgent, 512)
            );
            log.info(
                "Participant {} submitted attempt {} for quiz {}",
                participant.getId(),
                finalized.getId(),
                quizId
            );
            return toSubmissionResponse(finalized);
        });
    }

    public ParticipantQuizResultDto getParticipantResult(UUID quizId, AuthenticatedUser user) {
        Participant participant = resolveParticipant(user);
        readOnlyTransaction.executeWithoutResult(status -> findVisibleQuizOrThrow(quizId));
        expireActiveAttemptIfOverdue(quizId, participant.getId());

        return readOnlyTransaction.execute(status -> {
            Quiz quiz = findVisibleQuizOrThrow(quizId);
            List<QuizAttempt> attempts = attemptRepository.findByQuizIdAndParticipantIdOrderByAttemptNumberAsc(
                quizId,
                participant.getId()
            );
            boolean eligible = teamScoringAndShortlistService.isParticipantEligibleForPhase(
                participant.getId(),
                quiz.getPhase().getPhaseCode()
            );
            if (!eligible && attempts.isEmpty()) {
                throw new QuizAccessDeniedException("Your team is not eligible for this quiz");
            }
            return teamScoringAndShortlistService.buildParticipantResultView(quiz, participant.getId());
        });
    }

    public ParticipantSecurityEventResponse recordSecurityEvent(
        UUID quizId,
        UUID attemptId,
        RecordSecurityEventRequest request,
        AuthenticatedUser user,
        String clientIp,
        String userAgent
    ) {
        Participant participant = resolveParticipant(user);
        if (request == null || request.eventType() == null || !request.eventType().isClientSecurityReportable()) {
            throw new QuizDomainException("Unsupported examination security event type");
        }

        verifyAttemptOwnershipReadOnly(quizId, attemptId, participant.getId());
        expiryService.checkAndAutoSubmitIfExpired(attemptId);
        examEventRateLimiter.checkAndRecordAllowed(attemptId);

        SecurityEventOutcome outcome = transactionTemplate.execute(status ->
            recordSecurityEventLocked(quizId, attemptId, request, participant.getId(), clientIp, userAgent)
        );
        if (outcome == null) {
            throw new IllegalStateException("Unexpected empty transaction result");
        }
        if (outcome.expiredDuringRecord()) {
            expiryService.checkAndAutoSubmitIfExpired(attemptId);
            throw new QuizConflictException("Quiz attempt deadline has expired and was automatically submitted");
        }
        return outcome.response();
    }

    private SecurityEventOutcome recordSecurityEventLocked(
        UUID quizId,
        UUID attemptId,
        RecordSecurityEventRequest request,
        UUID participantId,
        String clientIp,
        String userAgent
    ) {
        QuizAttempt attempt = attemptRepository.findByIdForUpdate(attemptId)
            .filter(a -> a.getQuiz().getId().equals(quizId))
            .orElseThrow(() -> new ResourceNotFoundException("Quiz attempt not found"));

        if (!attempt.getParticipant().getId().equals(participantId)) {
            throw new QuizAccessDeniedException("You do not have access to modify this quiz attempt");
        }

        OffsetDateTime now = OffsetDateTime.now(utcClock);
        if (attempt.getStatus() == QuizAttemptStatus.IN_PROGRESS
            && scheduleDomainService.isAttemptExpired(attempt, now)) {
            return new SecurityEventOutcome(true, null);
        }
        if (attempt.getStatus() == QuizAttemptStatus.AUTO_SUBMITTED
            || attempt.getStatus() == QuizAttemptStatus.EXPIRED) {
            throw new QuizConflictException("Quiz attempt deadline has expired and was automatically submitted");
        }
        if (attempt.getStatus() != QuizAttemptStatus.IN_PROGRESS) {
            throw new QuizConflictException("Quiz attempt is already finalized and cannot accept security events");
        }

        Quiz quiz = attempt.getQuiz();
        QuizAttemptEventType eventType = request.eventType();
        int maxAllowed = quiz.getMaxPermittedViolations();
        ExamViolationPolicy policy = quiz.getViolationResponsePolicy();

        int dupWindowSeconds = quizProperties.getSecuritySettings().getDuplicateWindowSeconds();
        if (dupWindowSeconds > 0
            && eventType.isSuspiciousSignal()
            && eventRepository.existsByAttemptIdAndEventTypeAndOccurredAtAfter(
                attemptId,
                eventType,
                now.minusSeconds(dupWindowSeconds)
            )) {
            return new SecurityEventOutcome(false, new ParticipantSecurityEventResponse(
                false,
                eventType,
                attempt.getSuspiciousEventCount() >= 2 ? QuizEventSeverity.ALERT : QuizEventSeverity.WARN,
                attempt.getSuspiciousEventCount(),
                attempt.getTabSwitchCount(),
                attempt.getFullscreenExitCount(),
                maxAllowed,
                policy,
                attempt.isFlaggedForReview(),
                maxAllowed > 0 && attempt.getSuspiciousEventCount() >= maxAllowed,
                attempt.getStatus(),
                attempt.isAutoSubmitted(),
                now,
                null
            ));
        }

        boolean countsAsViolation = countsAsPolicyViolation(quiz, eventType);
        if (countsAsViolation) {
            attempt.setSuspiciousEventCount(attempt.getSuspiciousEventCount() + 1);
            if (eventType == QuizAttemptEventType.TAB_SWITCH || eventType == QuizAttemptEventType.TAB_HIDDEN) {
                attempt.setTabSwitchCount(attempt.getTabSwitchCount() + 1);
            } else if (eventType == QuizAttemptEventType.FULLSCREEN_EXIT) {
                attempt.setFullscreenExitCount(attempt.getFullscreenExitCount() + 1);
            }
        }

        int violationCount = attempt.getSuspiciousEventCount();
        boolean thresholdReached = countsAsViolation && maxAllowed > 0 && violationCount >= maxAllowed;
        QuizEventSeverity severity = resolveEventSeverity(countsAsViolation, violationCount, thresholdReached);

        String safeIp = truncate(clientIp, 64);
        String safeUa = truncate(userAgent, 512);
        if (safeIp != null) {
            attempt.setLastIp(safeIp);
        }

        QuizAttemptEvent event = new QuizAttemptEvent();
        event.setAttempt(attempt);
        event.setParticipant(attempt.getParticipant());
        event.setEventType(eventType);
        event.setSeverity(severity);
        event.setEventDetails(truncate(request.details(), 500));
        event.setIpAddress(safeIp);
        event.setUserAgent(safeUa);
        event.setClientTimestamp(request.clientTimestamp());
        event.setOccurredAt(now);
        eventRepository.save(event);

        String warningMessage = buildWarningMessage(
            countsAsViolation,
            eventType,
            violationCount,
            maxAllowed,
            thresholdReached,
            policy
        );

        boolean autoSubmittedNow = false;
        if (thresholdReached && policy != ExamViolationPolicy.WARN_ONLY) {
            attempt.setFlaggedForReview(true);
            attempt.setReviewFlagReason(
                truncate(
                    "Recorded " + violationCount + " examination security event(s) against threshold " + maxAllowed,
                    255
                )
            );
        }

        if (thresholdReached && policy == ExamViolationPolicy.AUTO_SUBMIT) {
            gradingService.gradeAndFinalizeAttempt(
                attempt,
                QuizAttemptStatus.AUTO_SUBMITTED,
                true,
                now,
                QuizAttemptEventType.ATTEMPT_AUTO_SUBMITTED,
                "Attempt finalized by policy (" + policy + ") at " + violationCount + " security events",
                safeIp,
                safeUa
            );
            autoSubmittedNow = true;
        } else {
            attemptRepository.saveAndFlush(attempt);
        }

        return new SecurityEventOutcome(false, new ParticipantSecurityEventResponse(
            true,
            eventType,
            severity,
            attempt.getSuspiciousEventCount(),
            attempt.getTabSwitchCount(),
            attempt.getFullscreenExitCount(),
            maxAllowed,
            policy,
            attempt.isFlaggedForReview(),
            thresholdReached,
            attempt.getStatus(),
            autoSubmittedNow || attempt.isAutoSubmitted(),
            now,
            warningMessage
        ));
    }

    private boolean countsAsPolicyViolation(Quiz quiz, QuizAttemptEventType eventType) {
        return switch (eventType) {
            case TAB_SWITCH, TAB_HIDDEN, WINDOW_BLUR -> quiz.isTabSwitchWarningsEnabled();
            case FULLSCREEN_EXIT -> quiz.isFullscreenRequired();
            case COPY_ATTEMPT, PASTE_ATTEMPT, CONTEXT_MENU_ATTEMPT, SHORTCUT_ATTEMPT -> true;
            default -> false;
        };
    }

    private QuizEventSeverity resolveEventSeverity(
        boolean countsAsViolation,
        int violationCount,
        boolean thresholdReached
    ) {
        if (!countsAsViolation) {
            return QuizEventSeverity.INFO;
        }
        if (thresholdReached || violationCount >= 2) {
            return QuizEventSeverity.ALERT;
        }
        return QuizEventSeverity.WARN;
    }

    private String buildWarningMessage(
        boolean countsAsViolation,
        QuizAttemptEventType eventType,
        int violationCount,
        int maxAllowed,
        boolean thresholdReached,
        ExamViolationPolicy policy
    ) {
        if (!countsAsViolation) {
            return null;
        }
        String limitText = maxAllowed > 0 ? violationCount + " of " + maxAllowed : String.valueOf(violationCount);
        if (thresholdReached) {
            return switch (policy) {
                case AUTO_SUBMIT ->
                    "Security threshold reached (" + limitText + "). Your attempt has been automatically submitted with your saved answers.";
                case PAUSE_ON_THRESHOLD ->
                    "Security threshold reached (" + limitText + "). Examination interaction is paused; re-enter fullscreen and acknowledge to continue.";
                case FLAG_FOR_REVIEW ->
                    "Serious security alert (" + limitText + "): Maximum permitted notices reached. This attempt has been flagged for administrator review.";
                case WARN_ONLY ->
                    "Security notice (" + limitText + "): Multiple focus, clipboard, or fullscreen changes have been recorded.";
            };
        }
        if (violationCount == 1) {
            return switch (eventType) {
                case FULLSCREEN_EXIT ->
                    "Warning (1/" + (maxAllowed > 0 ? maxAllowed : "unlimited") + "): Fullscreen mode was exited. Re-enter fullscreen to continue your exam.";
                case TAB_SWITCH, TAB_HIDDEN, WINDOW_BLUR ->
                    "Warning (1/" + (maxAllowed > 0 ? maxAllowed : "unlimited") + "): Switching tabs or leaving the exam window has been recorded.";
                default ->
                    "Warning (1/" + (maxAllowed > 0 ? maxAllowed : "unlimited") + "): Restricted examination action detected and recorded.";
            };
        }
        return "Serious Warning (" + limitText + "): Repeated examination rule notices are being logged for administrator review.";
    }

    private AnswerSaveResult saveAnswerLocked(
        UUID quizId,
        UUID attemptId,
        SaveQuizAnswerRequest request,
        UUID participantId,
        String clientIp,
        String userAgent
    ) {
        QuizAttempt attempt = attemptRepository.findByIdForUpdate(attemptId)
            .filter(a -> a.getQuiz().getId().equals(quizId))
            .orElseThrow(() -> new ResourceNotFoundException("Quiz attempt not found"));

        if (!attempt.getParticipant().getId().equals(participantId)) {
            throw new QuizAccessDeniedException("You do not have access to modify this quiz attempt");
        }

        OffsetDateTime now = OffsetDateTime.now(utcClock);
        if (attempt.getStatus() == QuizAttemptStatus.IN_PROGRESS
            && scheduleDomainService.isAttemptExpired(attempt, now)) {
            return new AnswerSaveResult(true, null);
        }
        if (attempt.getStatus() == QuizAttemptStatus.AUTO_SUBMITTED
            || attempt.getStatus() == QuizAttemptStatus.EXPIRED) {
            throw new QuizConflictException("Quiz attempt deadline has expired and was automatically submitted");
        }
        if (attempt.getStatus() != QuizAttemptStatus.IN_PROGRESS) {
            throw new QuizConflictException("Quiz attempt is already finalized and cannot be modified");
        }

        QuizAttemptAnswer answer = answerRepository.findByAttemptIdAndQuestionId(attemptId, request.questionId())
            .orElseThrow(() -> new QuizDomainException("Question does not belong to this quiz attempt"));

        if (request.selectedOptionId() == null) {
            answer.setSelectedOption(null);
            answer.setSelectedOptionLabel(null);
            answer.setAnsweredAt(null);
        } else {
            QuizQuestionOption selectedOption = optionRepository.findById(request.selectedOptionId())
                .orElseThrow(() -> new QuizDomainException("Selected answer option does not exist"));
            if (!selectedOption.getQuestion().getId().equals(request.questionId())) {
                throw new QuizDomainException("Selected option does not belong to the specified question");
            }
            answer.setSelectedOption(selectedOption);
            answer.setSelectedOptionLabel(selectedOption.getOptionLabel());
            answer.setAnsweredAt(now);
        }
        answerRepository.saveAndFlush(answer);

        int answeredCount = (int) answerRepository.countByAttemptIdAndSelectedOptionIsNotNull(attemptId);
        String safeIp = truncate(clientIp, 64);
        String safeUa = truncate(userAgent, 512);
        attempt.setAnsweredCount(answeredCount);
        if (safeIp != null) {
            attempt.setLastIp(safeIp);
        }
        attemptRepository.saveAndFlush(attempt);

        QuizAttemptEvent saveEvent = new QuizAttemptEvent();
        saveEvent.setAttempt(attempt);
        saveEvent.setParticipant(attempt.getParticipant());
        saveEvent.setEventType(QuizAttemptEventType.ANSWER_SAVED);
        saveEvent.setSeverity(QuizEventSeverity.INFO);
        saveEvent.setEventDetails("Saved answer state for question order " + answer.getDisplayOrder());
        saveEvent.setIpAddress(safeIp);
        saveEvent.setUserAgent(safeUa);
        eventRepository.save(saveEvent);

        ParticipantAnswerSaveResponse response = new ParticipantAnswerSaveResponse(
            attempt.getId(),
            request.questionId(),
            request.selectedOptionId(),
            answeredCount,
            attempt.getTotalQuestions(),
            now,
            attempt.getDeadlineAt()
        );
        return new AnswerSaveResult(false, response);
    }

    private void verifyAttemptOwnershipReadOnly(UUID quizId, UUID attemptId, UUID participantId) {
        readOnlyTransaction.executeWithoutResult(status -> findAttemptForQuizAndOwner(quizId, attemptId, participantId));
    }

    private Participant resolveParticipant(AuthenticatedUser user) {
        if (user == null || user.id() == null || !"PARTICIPANT".equals(user.accountType())) {
            throw new InvalidCredentialsException("Participant authentication required");
        }
        return readOnlyTransaction.execute(status ->
            participantRepository.findById(user.id())
                .orElseThrow(() -> new InvalidCredentialsException("Authenticated participant account not found"))
        );
    }

    private Quiz findVisibleQuizOrThrow(UUID quizId) {
        return quizRepository.findById(quizId)
            .filter(this::isQuizVisibleToParticipants)
            .orElseThrow(() -> new ResourceNotFoundException("Quiz not found"));
    }

    private Quiz findVisibleQuizForUpdateOrThrow(UUID quizId) {
        return quizRepository.findByIdForUpdate(quizId)
            .filter(this::isQuizVisibleToParticipants)
            .orElseThrow(() -> new ResourceNotFoundException("Quiz not found"));
    }

    private boolean isQuizVisibleToParticipants(Quiz quiz) {
        CompetitionPhase phase = quiz.getPhase();
        return phase != null
            && phase.isEnabled()
            && phase.getStatus() != PhaseStatus.DRAFT
            && quiz.getStatus() != QuizStatus.DRAFT
            && quiz.getStatus() != QuizStatus.ARCHIVED;
    }

    private QuizAttempt findAttemptForQuizAndOwner(UUID quizId, UUID attemptId, UUID participantId) {
        QuizAttempt attempt = attemptRepository.findById(attemptId)
            .filter(a -> a.getQuiz().getId().equals(quizId))
            .orElseThrow(() -> new ResourceNotFoundException("Quiz attempt not found"));
        if (!attempt.getParticipant().getId().equals(participantId)) {
            throw new QuizAccessDeniedException("You do not have access to this quiz attempt");
        }
        return attempt;
    }

    private void expireActiveAttemptIfOverdue(UUID quizId, UUID participantId) {
        Optional<UUID> activeId = readOnlyTransaction.execute(status ->
            attemptRepository.findByQuizIdAndParticipantIdAndStatus(
                    quizId,
                    participantId,
                    QuizAttemptStatus.IN_PROGRESS
                )
                .filter(attempt -> scheduleDomainService.isAttemptExpired(attempt, OffsetDateTime.now(utcClock)))
                .map(QuizAttempt::getId)
        );
        if (activeId != null && activeId.isPresent()) {
            expiryService.checkAndAutoSubmitIfExpired(activeId.get());
        }
    }

    private ParticipantQuizSummaryDto buildQuizSummary(
        Quiz quiz,
        Participant participant,
        OffsetDateTime serverNow
    ) {
        List<QuizAttempt> attempts = attemptRepository.findByQuizIdAndParticipantIdOrderByAttemptNumberAsc(
            quiz.getId(),
            participant.getId()
        );
        Optional<QuizAttempt> activeAttempt = attempts.stream()
            .filter(attempt -> attempt.getStatus() == QuizAttemptStatus.IN_PROGRESS)
            .findFirst();

        boolean eligible = teamScoringAndShortlistService.isParticipantEligibleForPhase(
            participant.getId(),
            quiz.getPhase().getPhaseCode()
        );
        long questionCount = questionRepository.countByQuizIdAndActiveTrue(quiz.getId());

        boolean inWindow = isWithinStartWindow(quiz, serverNow);
        boolean canStartNew = eligible
            && inWindow
            && questionCount > 0
            && activeAttempt.isEmpty()
            && attempts.size() < quiz.getMaxAttempts();

        return new ParticipantQuizSummaryDto(
            quiz.getId(),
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
            quiz.isNegativeMarkingEnabled(),
            quiz.getDefaultNegativeMarks(),
            quiz.getMaxAttempts(),
            questionCount,
            quiz.isZeroForUnanswered(),
            quiz.isResultsVisibleImmediately(),
            quiz.isResultsPublished(),
            eligible,
            canStartNew,
            attempts.size(),
            activeAttempt.map(QuizAttempt::getId).orElse(null),
            activeAttempt.map(QuizAttempt::getDeadlineAt).orElse(null),
            serverNow,
            quiz.isFullscreenRequired(),
            quiz.isTabSwitchWarningsEnabled(),
            quiz.getMaxPermittedViolations(),
            quiz.getViolationResponsePolicy()
        );
    }

    private boolean isWithinStartWindow(Quiz quiz, OffsetDateTime serverNow) {
        try {
            scheduleDomainService.assertQuizCanStartAt(quiz, serverNow);
            return true;
        } catch (QuizDomainException ex) {
            return false;
        }
    }

    private ParticipantQuizAttemptViewDto buildAttemptView(QuizAttempt attempt) {
        List<QuizAttemptAnswer> answers =
            answerRepository.findWithDetailsByAttemptIdOrderByDisplayOrderAsc(attempt.getId());
        List<ParticipantQuizQuestionDto> questions = answers.stream()
            .map(questionDomainService::toParticipantQuestionDto)
            .toList();

        return new ParticipantQuizAttemptViewDto(
            attempt.getId(),
            attempt.getQuiz().getId(),
            attempt.getQuiz().getTitle(),
            attempt.getAttemptNumber(),
            attempt.getStatus(),
            attempt.getStartedAt(),
            attempt.getDurationMinutesSnapshot(),
            attempt.getDeadlineAt(),
            attempt.getSubmittedAt(),
            attempt.isAutoSubmitted(),
            attempt.getTotalQuestions(),
            attempt.getAnsweredCount(),
            questions,
            OffsetDateTime.now(utcClock),
            attempt.getQuiz().isFullscreenRequired(),
            attempt.getQuiz().isTabSwitchWarningsEnabled(),
            attempt.getQuiz().getMaxPermittedViolations(),
            attempt.getQuiz().getViolationResponsePolicy(),
            attempt.getSuspiciousEventCount(),
            attempt.getTabSwitchCount(),
            attempt.getFullscreenExitCount(),
            attempt.isFlaggedForReview()
        );
    }

    private ParticipantQuizSubmissionResponse toSubmissionResponse(QuizAttempt attempt) {
        Quiz quiz = attempt.getQuiz();
        boolean resultsAvailable = quiz.isResultsVisibleImmediately() || quiz.isResultsPublished();
        return new ParticipantQuizSubmissionResponse(
            attempt.getId(),
            quiz.getId(),
            quiz.getTitle(),
            attempt.getAttemptNumber(),
            attempt.getStatus(),
            attempt.getStartedAt(),
            attempt.getDeadlineAt(),
            attempt.getSubmittedAt(),
            attempt.isAutoSubmitted(),
            attempt.getTotalQuestions(),
            attempt.getAnsweredCount(),
            resultsAvailable,
            resultsAvailable ? attempt.getScore() : null,
            resultsAvailable ? attempt.getMaxPossibleScore() : null
        );
    }

    private String buildOptionOrder(boolean randomizeOptions, long seed, UUID questionId) {
        if (!randomizeOptions) {
            return DEFAULT_OPTION_ORDER;
        }
        List<OptionLabel> labels = new ArrayList<>(Arrays.asList(OptionLabel.values()));
        long questionSeed = seed ^ questionId.getMostSignificantBits() ^ questionId.getLeastSignificantBits();
        Collections.shuffle(labels, new Random(questionSeed));
        return labels.stream().map(Enum::name).collect(Collectors.joining(","));
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() > maxLength ? trimmed.substring(0, maxLength) : trimmed;
    }

    private record AnswerSaveResult(
        boolean expiredDuringSave,
        ParticipantAnswerSaveResponse response
    ) {
    }

    private record SecurityEventOutcome(
        boolean expiredDuringRecord,
        ParticipantSecurityEventResponse response
    ) {
    }
}
