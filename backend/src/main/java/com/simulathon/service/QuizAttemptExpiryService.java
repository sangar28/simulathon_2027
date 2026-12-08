package com.simulathon.service;

import com.simulathon.entity.QuizAttempt;
import com.simulathon.entity.QuizAttemptEventType;
import com.simulathon.entity.QuizAttemptStatus;
import com.simulathon.repository.QuizAttemptRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Enforces server-authoritative quiz attempt expiration through both:
 * 1) a scheduled background expiry sweeper, and
 * 2) lazy expiry checks invoked when an attempt is accessed or saved.
 * Both paths execute inside REQUIRES_NEW transactions with pessimistic write locks
 * so auto-submissions commit atomically even when an outer request throws a conflict error.
 */
@Service
public class QuizAttemptExpiryService {

    private static final Logger log = LoggerFactory.getLogger(QuizAttemptExpiryService.class);

    private final QuizAttemptRepository attemptRepository;
    private final QuizAttemptGradingService gradingService;
    private final Clock utcClock;
    private final TransactionTemplate requiresNewTransaction;

    public QuizAttemptExpiryService(
        QuizAttemptRepository attemptRepository,
        QuizAttemptGradingService gradingService,
        Clock utcClock,
        PlatformTransactionManager transactionManager
    ) {
        this.attemptRepository = attemptRepository;
        this.gradingService = gradingService;
        this.utcClock = utcClock;
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.requiresNewTransaction = template;
    }

    @Scheduled(
        initialDelayString = "${app.quiz.expiry-sweeper.initial-delay-ms:30000}",
        fixedDelayString = "${app.quiz.expiry-sweeper.interval-ms:15000}"
    )
    public void sweepExpiredAttempts() {
        OffsetDateTime now = OffsetDateTime.now(utcClock);
        List<QuizAttempt> overdueAttempts;
        try {
            overdueAttempts = attemptRepository.findByStatusAndDeadlineAtBefore(QuizAttemptStatus.IN_PROGRESS, now);
        } catch (RuntimeException ex) {
            log.warn("Unable to query overdue quiz attempts during scheduled sweep: {}", ex.getMessage());
            return;
        }

        for (QuizAttempt candidate : overdueAttempts) {
            try {
                requiresNewTransaction.executeWithoutResult(status -> autoSubmitIfExpiredInternal(candidate.getId(), now));
            } catch (RuntimeException ex) {
                log.warn("Failed to auto-submit expired attempt {}", candidate.getId(), ex);
            }
        }
    }

    /**
     * Lazy expiry hook safe to invoke whenever an attempt is read, saved, or submitted.
     * Uses REQUIRES_NEW so an expired attempt stays persisted even if the caller rejects the operation.
     */
    public Optional<QuizAttempt> checkAndAutoSubmitIfExpired(UUID attemptId) {
        OffsetDateTime now = OffsetDateTime.now(utcClock);
        return requiresNewTransaction.execute(status -> autoSubmitIfExpiredInternal(attemptId, now));
    }

    private Optional<QuizAttempt> autoSubmitIfExpiredInternal(UUID attemptId, OffsetDateTime serverNow) {
        Optional<QuizAttempt> lockedOpt = attemptRepository.findByIdForUpdate(attemptId);
        if (lockedOpt.isEmpty()) {
            return Optional.empty();
        }
        QuizAttempt attempt = lockedOpt.get();
        if (attempt.getStatus() != QuizAttemptStatus.IN_PROGRESS) {
            return Optional.of(attempt);
        }
        if (serverNow.isBefore(attempt.getDeadlineAt())) {
            return Optional.of(attempt);
        }

        QuizAttempt saved = gradingService.gradeAndFinalizeAttempt(
            attempt,
            QuizAttemptStatus.AUTO_SUBMITTED,
            true,
            attempt.getDeadlineAt(),
            QuizAttemptEventType.ATTEMPT_AUTO_SUBMITTED,
            "Server auto-submitted expired attempt after deadline " + attempt.getDeadlineAt(),
            null,
            null
        );
        log.info("Auto-submitted expired quiz attempt {} for quiz {}", saved.getId(), saved.getQuiz().getId());
        return Optional.of(saved);
    }
}
