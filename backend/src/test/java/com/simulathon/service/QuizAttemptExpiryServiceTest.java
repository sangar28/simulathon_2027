package com.simulathon.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulathon.config.TimeConfig;
import com.simulathon.entity.Admin;
import com.simulathon.entity.CompetitionPhase;
import com.simulathon.entity.OptionLabel;
import com.simulathon.entity.Participant;
import com.simulathon.entity.ParticipantRole;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.PhaseStatus;
import com.simulathon.entity.QuestionType;
import com.simulathon.entity.Quiz;
import com.simulathon.entity.QuizAttempt;
import com.simulathon.entity.QuizAttemptAnswer;
import com.simulathon.entity.QuizAttemptEventType;
import com.simulathon.entity.QuizAttemptStatus;
import com.simulathon.entity.QuizQuestion;
import com.simulathon.entity.QuizQuestionOption;
import com.simulathon.entity.QuizStatus;
import com.simulathon.entity.Team;
import com.simulathon.entity.TeamQuizResult;
import com.simulathon.repository.AdminRepository;
import com.simulathon.repository.CompetitionPhaseRepository;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.QuizAttemptAnswerRepository;
import com.simulathon.repository.QuizAttemptEventRepository;
import com.simulathon.repository.QuizAttemptRepository;
import com.simulathon.repository.QuizQuestionRepository;
import com.simulathon.repository.QuizRepository;
import com.simulathon.repository.TeamQuizResultRepository;
import com.simulathon.repository.TeamRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase.Replace;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@AutoConfigureTestDatabase(replace = Replace.NONE)
@Import({
    TimeConfig.class,
    QuizQuestionDomainService.class,
    TeamScoringAndShortlistService.class,
    QuizAttemptGradingService.class,
    QuizAttemptExpiryService.class
})
@TestPropertySource(properties = {
    "DB_URL=jdbc:h2:mem:quiz_expiry_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "DB_USERNAME=sa",
    "DB_PASSWORD=",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false"
})
class QuizAttemptExpiryServiceTest {

    @Autowired
    private QuizAttemptExpiryService expiryService;

    @Autowired
    private AdminRepository adminRepository;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private ParticipantRepository participantRepository;

    @Autowired
    private CompetitionPhaseRepository phaseRepository;

    @Autowired
    private QuizRepository quizRepository;

    @Autowired
    private QuizQuestionRepository questionRepository;

    @Autowired
    private QuizAttemptRepository attemptRepository;

    @Autowired
    private QuizAttemptAnswerRepository answerRepository;

    @Autowired
    private QuizAttemptEventRepository eventRepository;

    @Autowired
    private TeamQuizResultRepository teamQuizResultRepository;

    @Autowired
    private QuizQuestionDomainService questionDomainService;

    @Test
    void scheduledSweeperAndLazyExpiryAutoSubmitExpiredAttemptsIdempotentlyAndGradeSavedAnswers() {
        Admin admin = new Admin();
        admin.setUsername("expiry_admin_" + System.nanoTime());
        admin.setPasswordHash("$2a$12$dummyHashForExpiryServiceTest12345678901234567");
        admin = adminRepository.saveAndFlush(admin);

        CompetitionPhase phase = new CompetitionPhase();
        phase.setPhaseCode(PhaseCode.ROUND_1);
        phase.setDisplayOrder(1);
        phase.setTitle("Round 1");
        phase.setTimezone("Asia/Kolkata");
        phase.setStatus(PhaseStatus.OPEN);
        phase.setEnabled(true);
        phase.setCreatedByAdmin(admin);
        phase = phaseRepository.saveAndFlush(phase);

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        Quiz quiz = new Quiz();
        quiz.setPhase(phase);
        quiz.setTitle("Timed Olympiad");
        quiz.setStatus(QuizStatus.OPEN);
        quiz.setDurationMinutes(30);
        quiz.setOpenAt(now.minusHours(2));
        quiz.setCloseAt(now.plusHours(2));
        quiz.setTotalMarks(new BigDecimal("12.00"));
        quiz.setDefaultMarksPerQuestion(new BigDecimal("4.00"));
        quiz.setQualifyingMark(new BigDecimal("2.00"));
        quiz.setNegativeMarkingEnabled(true);
        quiz.setDefaultNegativeMarks(new BigDecimal("1.00"));
        quiz.setMaxAttempts(1);
        quiz = quizRepository.saveAndFlush(quiz);

        QuizQuestion q1 = createQuestion(quiz, 1, "Correct Q1", OptionLabel.A);
        QuizQuestion q2 = createQuestion(quiz, 2, "Wrong Q2", OptionLabel.B);
        QuizQuestion q3 = createQuestion(quiz, 3, "Unanswered Q3", OptionLabel.C);

        Team team = new Team();
        team.setTeamRegistrationId("TH27-SIM-0099");
        team.setTeamName("Expiry Team");
        team.setCollegeName("PSG College");
        team = teamRepository.saveAndFlush(team);

        Participant m1 = createMember(team, "m1@psg.edu", ParticipantRole.LEADER);
        createMember(team, "m2@psg.edu", ParticipantRole.MEMBER);
        createMember(team, "m3@psg.edu", ParticipantRole.MEMBER);

        // Overdue attempt (deadline 5 minutes ago) -> should be auto-submitted (+4 - 1 + 0 = 3.00)
        QuizAttempt overdueAttempt = new QuizAttempt();
        overdueAttempt.setQuiz(quiz);
        overdueAttempt.setParticipant(m1);
        overdueAttempt.setTeam(team);
        overdueAttempt.setAttemptNumber(1);
        overdueAttempt.setStatus(QuizAttemptStatus.IN_PROGRESS);
        overdueAttempt.setStartedAt(now.minusMinutes(35));
        overdueAttempt.setDurationMinutesSnapshot(30);
        overdueAttempt.setDeadlineAt(now.minusMinutes(5));
        overdueAttempt.setTotalQuestions(3);
        overdueAttempt.setMaxPossibleScore(new BigDecimal("12.00"));
        overdueAttempt = attemptRepository.saveAndFlush(overdueAttempt);

        saveAnswer(overdueAttempt, q1, 1, q1.getOptions().get(0)); // Correct (+4)
        saveAnswer(overdueAttempt, q2, 2, q2.getOptions().get(0)); // Wrong (-1)
        saveAnswer(overdueAttempt, q3, 3, null);                     // Unanswered (0)

        // Lazy expiry check auto-submits and scores atomically
        QuizAttempt afterLazy = expiryService.checkAndAutoSubmitIfExpired(overdueAttempt.getId()).orElseThrow();
        assertThat(afterLazy.getStatus()).isEqualTo(QuizAttemptStatus.AUTO_SUBMITTED);
        assertThat(afterLazy.isAutoSubmitted()).isTrue();
        assertThat(afterLazy.getAnsweredCount()).isEqualTo(2);
        assertThat(afterLazy.getCorrectCount()).isEqualTo(1);
        assertThat(afterLazy.getWrongCount()).isEqualTo(1);
        assertThat(afterLazy.getScore()).isEqualByComparingTo("3.00");

        // Scheduled sweeper & repeated lazy call are idempotent (only 1 AUTO_SUBMITTED event)
        expiryService.sweepExpiredAttempts();
        expiryService.checkAndAutoSubmitIfExpired(overdueAttempt.getId());

        assertThat(eventRepository.countByAttemptIdAndEventType(
            overdueAttempt.getId(),
            QuizAttemptEventType.ATTEMPT_AUTO_SUBMITTED
        )).isEqualTo(1);

        TeamQuizResult teamResult = teamQuizResultRepository.findByQuizIdAndTeamId(quiz.getId(), team.getId())
            .orElseThrow();
        assertThat(teamResult.getTotalRegisteredMembers()).isEqualTo(3);
        assertThat(teamResult.getCompletedAttemptsCount()).isEqualTo(1);
        assertThat(teamResult.getAbsentMembersCount()).isEqualTo(2);
        assertThat(teamResult.getTeamAverageScore()).isEqualByComparingTo("1.00"); // 3.00 / 3
    }

    private QuizQuestion createQuestion(Quiz quiz, int order, String text, OptionLabel correctLabel) {
        QuizQuestion q = new QuizQuestion();
        q.setQuiz(quiz);
        q.setQuestionOrder(order);
        q.setQuestionType(QuestionType.SINGLE_CHOICE);
        q.setQuestionText(text);
        q.setQuestionHash(questionDomainService.computeQuestionHash(text));
        q.setMarks(new BigDecimal("4.00"));
        q.setNegativeMarks(new BigDecimal("1.00"));
        for (OptionLabel label : OptionLabel.values()) {
            QuizQuestionOption opt = new QuizQuestionOption();
            opt.setOptionLabel(label);
            opt.setOptionOrder(label.getDefaultOrder());
            opt.setOptionText(text + " " + label.name());
            opt.setCorrect(label == correctLabel);
            q.addOption(opt);
        }
        return questionRepository.saveAndFlush(q);
    }

    private Participant createMember(Team team, String email, ParticipantRole role) {
        Participant p = new Participant();
        p.setTeam(team);
        p.setFullName("Member " + email);
        p.setEmail(email);
        p.setPhone("9876543210");
        p.setDepartment("Mechanical");
        p.setPasswordHash("$2a$12$dummyHashForMember12345678901234567890123456");
        p.setRole(role);
        return participantRepository.saveAndFlush(p);
    }

    private void saveAnswer(QuizAttempt attempt, QuizQuestion question, int displayOrder, QuizQuestionOption selected) {
        QuizAttemptAnswer ans = new QuizAttemptAnswer();
        ans.setAttempt(attempt);
        ans.setQuestion(question);
        ans.setDisplayOrder(displayOrder);
        ans.setOptionOrder("A,B,C,D");
        ans.setSelectedOption(selected);
        ans.setSelectedOptionLabel(selected != null ? selected.getOptionLabel() : null);
        answerRepository.saveAndFlush(ans);
    }
}
