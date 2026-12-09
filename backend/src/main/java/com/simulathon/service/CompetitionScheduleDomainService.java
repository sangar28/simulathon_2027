package com.simulathon.service;

import com.simulathon.entity.CompetitionPhase;
import com.simulathon.entity.PhaseStatus;
import com.simulathon.entity.Quiz;
import com.simulathon.entity.QuizAttempt;
import com.simulathon.entity.QuizAttemptStatus;
import com.simulathon.entity.QuizStatus;
import com.simulathon.exception.QuizDomainException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import org.springframework.stereotype.Service;

/**
 * Validates competition phase schedules, Round 1 quiz configuration windows,
 * attempt start eligibility, and immutable server-authoritative attempt deadlines.
 */
@Service
public class CompetitionScheduleDomainService {

    private static final int MAX_QUIZ_DURATION_MINUTES = 600;

    private final Clock utcClock;

    public CompetitionScheduleDomainService(Clock utcClock) {
        this.utcClock = utcClock;
    }

    public void validatePhaseSchedule(CompetitionPhase phase) {
        if (phase == null) {
            throw new QuizDomainException("Competition phase is required");
        }
        if (phase.getPhaseCode() == null) {
            throw new QuizDomainException("Phase code is required");
        }
        if (phase.getDisplayOrder() <= 0) {
            throw new QuizDomainException("Phase display order must be positive");
        }
        if (phase.getTitle() == null || phase.getTitle().isBlank()) {
            throw new QuizDomainException("Phase title is required");
        }
        validateTimezone(phase.getTimezone());

        if (phase.getStartAt() != null && phase.getEndAt() != null
            && !phase.getEndAt().isAfter(phase.getStartAt())) {
            throw new QuizDomainException("Phase endAt must be strictly after startAt");
        }
        if (phase.getSubmissionOpenAt() != null && phase.getSubmissionDeadlineAt() != null
            && !phase.getSubmissionDeadlineAt().isAfter(phase.getSubmissionOpenAt())) {
            throw new QuizDomainException("Submission deadlineAt must be strictly after submissionOpenAt");
        }
        if (phase.getEventStartTime() != null && phase.getEventEndTime() != null
            && !phase.getEventEndTime().isAfter(phase.getEventStartTime())) {
            throw new QuizDomainException("Offline event endTime must be strictly after eventStartTime");
        }
    }

    public void validateQuizConfiguration(Quiz quiz) {
        if (quiz == null) {
            throw new QuizDomainException("Quiz configuration is required");
        }
        if (quiz.getPhase() == null) {
            throw new QuizDomainException("Quiz must be linked to a competition phase");
        }
        if (quiz.getTitle() == null || quiz.getTitle().isBlank()) {
            throw new QuizDomainException("Quiz title is required");
        }
        if (quiz.getDurationMinutes() <= 0 || quiz.getDurationMinutes() > MAX_QUIZ_DURATION_MINUTES) {
            throw new QuizDomainException("Quiz duration must be between 1 and 600 minutes");
        }
        if (quiz.getOpenAt() == null || quiz.getCloseAt() == null || !quiz.getCloseAt().isAfter(quiz.getOpenAt())) {
            throw new QuizDomainException("Quiz closing time must be strictly after opening time");
        }
        if (quiz.getTotalMarks() == null || quiz.getTotalMarks().compareTo(BigDecimal.ZERO) <= 0) {
            throw new QuizDomainException("Total marks must be greater than zero");
        }
        if (quiz.getDefaultMarksPerQuestion() == null
            || quiz.getDefaultMarksPerQuestion().compareTo(BigDecimal.ZERO) <= 0) {
            throw new QuizDomainException("Default marks per question must be greater than zero");
        }
        if (quiz.getQualifyingMark() == null || quiz.getQualifyingMark().compareTo(BigDecimal.ZERO) < 0) {
            throw new QuizDomainException("Qualifying mark cannot be negative");
        }
        if (quiz.getQualifyingMark().compareTo(quiz.getTotalMarks()) > 0) {
            throw new QuizDomainException("Qualifying mark cannot exceed total marks");
        }
        if (quiz.getDefaultNegativeMarks() == null || quiz.getDefaultNegativeMarks().compareTo(BigDecimal.ZERO) < 0) {
            throw new QuizDomainException("Default negative marks cannot be negative");
        }
        if (!quiz.isNegativeMarkingEnabled()
            && quiz.getDefaultNegativeMarks().compareTo(BigDecimal.ZERO) != 0) {
            throw new QuizDomainException("Default negative marks must be zero when negative marking is disabled");
        }
        if (quiz.getMaxAttempts() < 1) {
            throw new QuizDomainException("Maximum attempts must be at least 1");
        }
        if (quiz.getMaxPermittedViolations() < 0 || quiz.getMaxPermittedViolations() > 100) {
            throw new QuizDomainException("Maximum permitted security violations must be between 0 and 100");
        }
        if (quiz.getViolationResponsePolicy() == null) {
            throw new QuizDomainException("Violation response policy is required");
        }
    }

    public void assertQuizCanStartAt(Quiz quiz, OffsetDateTime serverNow) {
        validateQuizConfiguration(quiz);
        CompetitionPhase phase = quiz.getPhase();
        if (!phase.isEnabled() || phase.getStatus() != PhaseStatus.OPEN) {
            throw new QuizDomainException("Competition phase is not open for quiz attempts");
        }
        if (quiz.getStatus() != QuizStatus.OPEN) {
            throw new QuizDomainException("Quiz is not open for attempts");
        }
        if (serverNow.isBefore(quiz.getOpenAt())) {
            throw new QuizDomainException("Quiz has not opened yet");
        }
        if (!serverNow.isBefore(quiz.getCloseAt())) {
            throw new QuizDomainException("Quiz availability window has closed");
        }
        if (phase.getStartAt() != null && serverNow.isBefore(phase.getStartAt())) {
            throw new QuizDomainException("Phase window has not started yet");
        }
        if (phase.getEndAt() != null && !serverNow.isBefore(phase.getEndAt())) {
            throw new QuizDomainException("Phase window has ended");
        }
    }

    /**
     * Computes an immutable server-side deadline when an attempt begins.
     * Later changes to quiz duration or closing time do not retroactively modify stored deadlines.
     */
    public OffsetDateTime computeInitialAttemptDeadline(Quiz quiz, OffsetDateTime startedAt) {
        assertQuizCanStartAt(quiz, startedAt);
        OffsetDateTime durationDeadline = startedAt.plusMinutes(quiz.getDurationMinutes());
        OffsetDateTime effectiveDeadline = durationDeadline.isAfter(quiz.getCloseAt())
            ? quiz.getCloseAt()
            : durationDeadline;
        if (!effectiveDeadline.isAfter(startedAt)) {
            throw new QuizDomainException("Insufficient remaining window to start quiz attempt");
        }
        return effectiveDeadline;
    }

    public boolean isAttemptExpired(QuizAttempt attempt, OffsetDateTime serverNow) {
        if (attempt == null) {
            throw new QuizDomainException("Quiz attempt is required");
        }
        if (attempt.getStatus() != QuizAttemptStatus.IN_PROGRESS) {
            return false;
        }
        return !serverNow.isBefore(attempt.getDeadlineAt());
    }

    public OffsetDateTime currentUtcTime() {
        return OffsetDateTime.now(utcClock);
    }

    private void validateTimezone(String timezone) {
        if (timezone == null || timezone.isBlank()) {
            throw new QuizDomainException("Timezone is required");
        }
        try {
            ZoneId.of(timezone.trim());
        } catch (DateTimeException ex) {
            throw new QuizDomainException("Invalid timezone identifier: " + timezone);
        }
    }
}
