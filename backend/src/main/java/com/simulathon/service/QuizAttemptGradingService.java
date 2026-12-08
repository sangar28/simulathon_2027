package com.simulathon.service;

import com.simulathon.entity.Quiz;
import com.simulathon.entity.QuizAttempt;
import com.simulathon.entity.QuizAttemptAnswer;
import com.simulathon.entity.QuizAttemptEvent;
import com.simulathon.entity.QuizAttemptEventType;
import com.simulathon.entity.QuizAttemptStatus;
import com.simulathon.entity.QuizEventSeverity;
import com.simulathon.entity.QuizQuestion;
import com.simulathon.entity.QuizQuestionOption;
import com.simulathon.repository.QuizAttemptAnswerRepository;
import com.simulathon.repository.QuizAttemptEventRepository;
import com.simulathon.repository.QuizAttemptRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Performs authoritative backend answer grading, attempt finalization,
 * lifecycle event recording, and team score recalculation for both manual
 * and automatic quiz submissions.
 */
@Service
public class QuizAttemptGradingService {

    private final QuizAttemptRepository attemptRepository;
    private final QuizAttemptAnswerRepository answerRepository;
    private final QuizAttemptEventRepository eventRepository;
    private final TeamScoringAndShortlistService teamScoringAndShortlistService;

    public QuizAttemptGradingService(
        QuizAttemptRepository attemptRepository,
        QuizAttemptAnswerRepository answerRepository,
        QuizAttemptEventRepository eventRepository,
        TeamScoringAndShortlistService teamScoringAndShortlistService
    ) {
        this.attemptRepository = attemptRepository;
        this.answerRepository = answerRepository;
        this.eventRepository = eventRepository;
        this.teamScoringAndShortlistService = teamScoringAndShortlistService;
    }

    @Transactional
    public QuizAttempt gradeAndFinalizeAttempt(
        QuizAttempt attempt,
        QuizAttemptStatus targetStatus,
        boolean autoSubmitted,
        OffsetDateTime submittedAt,
        QuizAttemptEventType eventType,
        String eventDetails,
        String ipAddress,
        String userAgent
    ) {
        Quiz quiz = attempt.getQuiz();
        List<QuizAttemptAnswer> answers =
            answerRepository.findWithDetailsByAttemptIdOrderByDisplayOrderAsc(attempt.getId());

        int answeredCount = 0;
        int correctCount = 0;
        int wrongCount = 0;
        BigDecimal totalScore = BigDecimal.ZERO;

        for (QuizAttemptAnswer answer : answers) {
            QuizQuestion question = answer.getQuestion();
            QuizQuestionOption selected = answer.getSelectedOption();
            if (selected == null) {
                answer.setCorrect(false);
                answer.setMarksAwarded(BigDecimal.ZERO);
                continue;
            }
            answeredCount++;
            if (selected.isCorrect()) {
                correctCount++;
                BigDecimal awarded = question.getMarks() != null ? question.getMarks() : BigDecimal.ZERO;
                answer.setCorrect(true);
                answer.setMarksAwarded(awarded);
                totalScore = totalScore.add(awarded);
            } else {
                wrongCount++;
                BigDecimal penalty = quiz.isNegativeMarkingEnabled() && question.getNegativeMarks() != null
                    ? question.getNegativeMarks().negate()
                    : BigDecimal.ZERO;
                answer.setCorrect(false);
                answer.setMarksAwarded(penalty);
                totalScore = totalScore.add(penalty);
            }
        }
        answerRepository.saveAll(answers);

        attempt.setStatus(targetStatus);
        attempt.setAutoSubmitted(autoSubmitted);
        attempt.setSubmittedAt(submittedAt);
        attempt.setAnsweredCount(answeredCount);
        attempt.setCorrectCount(correctCount);
        attempt.setWrongCount(wrongCount);
        attempt.setScore(totalScore.setScale(2, RoundingMode.HALF_UP));
        if (ipAddress != null && !ipAddress.isBlank()) {
            attempt.setLastIp(ipAddress);
        }
        QuizAttempt saved = attemptRepository.saveAndFlush(attempt);

        QuizAttemptEvent event = new QuizAttemptEvent();
        event.setAttempt(saved);
        event.setParticipant(saved.getParticipant());
        event.setEventType(eventType);
        event.setSeverity(QuizEventSeverity.INFO);
        event.setEventDetails(eventDetails);
        event.setIpAddress(ipAddress);
        event.setUserAgent(userAgent);
        eventRepository.save(event);

        teamScoringAndShortlistService.recalculateTeamQuizResult(quiz, saved.getTeam());
        return saved;
    }
}
