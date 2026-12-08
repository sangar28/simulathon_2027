package com.simulathon.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulathon.config.TimeConfig;
import com.simulathon.entity.Admin;
import com.simulathon.entity.CompetitionPhase;
import com.simulathon.entity.OptionLabel;
import com.simulathon.entity.Participant;
import com.simulathon.entity.ParticipantRole;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.PhaseShortlistDecision;
import com.simulathon.entity.PhaseStatus;
import com.simulathon.entity.PhaseSubmission;
import com.simulathon.entity.PhaseSubmissionStatus;
import com.simulathon.entity.QuestionType;
import com.simulathon.entity.Quiz;
import com.simulathon.entity.QuizAttempt;
import com.simulathon.entity.QuizAttemptAnswer;
import com.simulathon.entity.QuizAttemptEvent;
import com.simulathon.entity.QuizAttemptEventType;
import com.simulathon.entity.QuizAttemptStatus;
import com.simulathon.entity.QuizEventSeverity;
import com.simulathon.entity.QuizImport;
import com.simulathon.entity.QuizImportStatus;
import com.simulathon.entity.QuizQuestion;
import com.simulathon.entity.QuizQuestionOption;
import com.simulathon.entity.QuizStatus;
import com.simulathon.entity.ShortlistDecisionType;
import com.simulathon.entity.Team;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import com.simulathon.entity.TeamPhaseStatus;
import com.simulathon.entity.TeamQuizResult;
import com.simulathon.service.QuizQuestionDomainService;
import com.simulathon.service.TeamScoringAndShortlistService;
import jakarta.persistence.EntityManager;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.TestPropertySource;

@DataJpaTest
@AutoConfigureTestDatabase(replace = Replace.NONE)
@Import({TimeConfig.class, QuizQuestionDomainService.class, TeamScoringAndShortlistService.class})
@TestPropertySource(properties = {
    "DB_URL=jdbc:h2:mem:quiz_repo_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "DB_USERNAME=sa",
    "DB_PASSWORD=",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false"
})
class QuizEngineRepositoryTest {

    @Autowired
    private EntityManager entityManager;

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
    private QuizImportRepository quizImportRepository;

    @Autowired
    private QuizQuestionRepository questionRepository;

    @Autowired
    private QuizQuestionOptionRepository optionRepository;

    @Autowired
    private QuizAttemptRepository attemptRepository;

    @Autowired
    private QuizAttemptAnswerRepository attemptAnswerRepository;

    @Autowired
    private QuizAttemptEventRepository attemptEventRepository;

    @Autowired
    private TeamQuizResultRepository teamQuizResultRepository;

    @Autowired
    private TeamPhaseStatusRepository teamPhaseStatusRepository;

    @Autowired
    private PhaseShortlistDecisionRepository shortlistDecisionRepository;

    @Autowired
    private PhaseSubmissionRepository phaseSubmissionRepository;

    @Autowired
    private QuizQuestionDomainService questionDomainService;

    @Autowired
    private TeamScoringAndShortlistService scoringAndShortlistService;

    @Test
    void enforcesUniquePhaseCodeAndQuizQuestionHashConstraints() {
        Admin admin = createAdmin("quiz_admin");
        CompetitionPhase round1 = createPhase(PhaseCode.ROUND_1, 1, "Round 1 Olympiad", admin);
        phaseRepository.saveAndFlush(round1);

        CompetitionPhase duplicatePhase = createPhase(PhaseCode.ROUND_1, 2, "Duplicate Round 1", admin);
        assertThatThrownBy(() -> phaseRepository.saveAndFlush(duplicatePhase))
            .isInstanceOf(DataIntegrityViolationException.class);
        entityManager.clear();

        CompetitionPhase persistedRound1 = phaseRepository.findByPhaseCode(PhaseCode.ROUND_1).orElseThrow();
        Admin persistedAdmin = adminRepository.findByUsernameIgnoreCase("quiz_admin").orElseThrow();
        Quiz quiz = createQuiz(persistedRound1, persistedAdmin, new BigDecimal("60.00"));
        quiz = quizRepository.saveAndFlush(quiz);

        QuizImport quizImport = new QuizImport();
        quizImport.setQuiz(quiz);
        quizImport.setUploadedByAdmin(persistedAdmin);
        quizImport.setConfirmedByAdmin(persistedAdmin);
        quizImport.setOriginalFilename("round1_bank.xlsx");
        quizImport.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        quizImport.setFileSizeBytes(2048L);
        quizImport.setFileSha256("a".repeat(64));
        quizImport.setStatus(QuizImportStatus.IMPORTED);
        quizImport.setTotalRows(1);
        quizImport.setValidRows(1);
        quizImport.setInvalidRows(0);
        quizImport.setImportedCount(1);
        quizImport.setConfirmedAt(OffsetDateTime.now(ZoneOffset.UTC));
        quizImport = quizImportRepository.saveAndFlush(quizImport);

        String hash = questionDomainService.computeQuestionHash("What is Bernoulli's principle?");
        QuizQuestion q1 = buildQuestion(quiz, quizImport, 1, "What is Bernoulli's principle?", hash);
        questionRepository.saveAndFlush(q1);

        QuizQuestion duplicateHashQuestion = buildQuestion(
            quiz,
            quizImport,
            2,
            "What is Bernoulli's principle?",
            hash
        );
        assertThatThrownBy(() -> questionRepository.saveAndFlush(duplicateHashQuestion))
            .isInstanceOf(DataIntegrityViolationException.class);
        entityManager.clear();

        List<QuizQuestion> loaded = questionRepository.findByQuizIdAndActiveTrueOrderByQuestionOrderAsc(quiz.getId());
        assertThat(loaded).hasSize(1);
        assertThat(loaded.getFirst().getOptions()).hasSize(4);
        assertThat(optionRepository.countByQuestionIdAndIsCorrectTrue(loaded.getFirst().getId())).isEqualTo(1);
    }

    @Test
    void rejectsDuplicateAttemptNumbersAndPersistsAnswersAndAuditEvents() {
        Admin admin = createAdmin("attempt_admin");
        CompetitionPhase round1 = phaseRepository.saveAndFlush(
            createPhase(PhaseCode.ROUND_1, 1, "Round 1 Olympiad", admin)
        );
        Quiz quiz = quizRepository.saveAndFlush(createQuiz(round1, admin, new BigDecimal("50.00")));
        QuizQuestion question = questionRepository.saveAndFlush(
            buildQuestion(
                quiz,
                null,
                1,
                "Which law governs heat conduction?",
                questionDomainService.computeQuestionHash("Which law governs heat conduction?")
            )
        );
        Team team = createTeam("TH27-SIM-0001", "Aero Guild", 3);
        Participant member = team.getParticipants().getFirst();

        OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC);
        QuizAttempt attempt1 = new QuizAttempt();
        attempt1.setQuiz(quiz);
        attempt1.setParticipant(member);
        attempt1.setTeam(team);
        attempt1.setAttemptNumber(1);
        attempt1.setStatus(QuizAttemptStatus.IN_PROGRESS);
        attempt1.setStartedAt(start);
        attempt1.setDurationMinutesSnapshot(45);
        attempt1.setDeadlineAt(start.plusMinutes(45));
        attempt1.setTotalQuestions(1);
        attempt1.setMaxPossibleScore(new BigDecimal("100.00"));
        attempt1 = attemptRepository.saveAndFlush(attempt1);

        QuizAttemptAnswer answer = new QuizAttemptAnswer();
        answer.setAttempt(attempt1);
        answer.setQuestion(question);
        answer.setDisplayOrder(1);
        answer.setOptionOrder("B,D,A,C");
        answer.setSelectedOption(question.getOptions().getFirst());
        answer.setSelectedOptionLabel(OptionLabel.A);
        answer.setAnsweredAt(start.plusMinutes(1));
        attemptAnswerRepository.saveAndFlush(answer);

        QuizAttemptEvent focusEvent = new QuizAttemptEvent();
        focusEvent.setAttempt(attempt1);
        focusEvent.setParticipant(member);
        focusEvent.setEventType(QuizAttemptEventType.TAB_HIDDEN);
        focusEvent.setSeverity(QuizEventSeverity.WARN);
        focusEvent.setEventDetails("Tab hidden for 4 seconds");
        focusEvent.setIpAddress("127.0.0.1");
        attemptEventRepository.saveAndFlush(focusEvent);

        assertThat(attemptAnswerRepository.countByAttemptIdAndSelectedOptionIsNotNull(attempt1.getId())).isEqualTo(1);
        assertThat(attemptEventRepository.countByAttemptIdAndEventType(attempt1.getId(), QuizAttemptEventType.TAB_HIDDEN))
            .isEqualTo(1);

        QuizAttempt duplicateAttemptNumber = new QuizAttempt();
        duplicateAttemptNumber.setQuiz(quiz);
        duplicateAttemptNumber.setParticipant(member);
        duplicateAttemptNumber.setTeam(team);
        duplicateAttemptNumber.setAttemptNumber(1);
        duplicateAttemptNumber.setStatus(QuizAttemptStatus.IN_PROGRESS);
        duplicateAttemptNumber.setStartedAt(start.plusMinutes(2));
        duplicateAttemptNumber.setDurationMinutesSnapshot(45);
        duplicateAttemptNumber.setDeadlineAt(start.plusMinutes(47));
        duplicateAttemptNumber.setTotalQuestions(1);
        duplicateAttemptNumber.setMaxPossibleScore(new BigDecimal("100.00"));

        assertThatThrownBy(() -> attemptRepository.saveAndFlush(duplicateAttemptNumber))
            .isInstanceOf(DataIntegrityViolationException.class);
        entityManager.clear();
    }

    @Test
    void calculatesTeamAverageWithAbsentAsZeroAndAppliesIndependentManualShortlisting() {
        Admin admin = createAdmin("shortlist_admin");
        CompetitionPhase round1 = phaseRepository.saveAndFlush(
            createPhase(PhaseCode.ROUND_1, 1, "Round 1", admin)
        );
        CompetitionPhase round2 = phaseRepository.saveAndFlush(
            createPhase(PhaseCode.ROUND_2, 2, "Round 2", admin)
        );
        Quiz quiz = quizRepository.saveAndFlush(createQuiz(round1, admin, new BigDecimal("65.00")));

        // Team Alpha: 4 members, scores 80, 90, 70, absent (0) => sum = 240, avg = 60.00 (< 65 qualifying mark)
        Team alpha = createTeam("TH27-SIM-0010", "Team Alpha", 4);
        recordCompletedAttempt(quiz, alpha, alpha.getParticipants().get(0), new BigDecimal("80.00"));
        recordCompletedAttempt(quiz, alpha, alpha.getParticipants().get(1), new BigDecimal("90.00"));
        recordCompletedAttempt(quiz, alpha, alpha.getParticipants().get(2), new BigDecimal("70.00"));

        // Team Beta: 3 members, all scored 80 => avg = 80.00 (>= 65 qualifying mark)
        Team beta = createTeam("TH27-SIM-0011", "Team Beta", 3);
        for (Participant participant : beta.getParticipants()) {
            recordCompletedAttempt(quiz, beta, participant, new BigDecimal("80.00"));
        }

        TeamQuizResult alphaResult = scoringAndShortlistService.recalculateTeamQuizResult(quiz, alpha);
        TeamQuizResult betaResult = scoringAndShortlistService.recalculateTeamQuizResult(quiz, beta);

        assertThat(alphaResult.getTotalRegisteredMembers()).isEqualTo(4);
        assertThat(alphaResult.getCompletedAttemptsCount()).isEqualTo(3);
        assertThat(alphaResult.getAbsentMembersCount()).isEqualTo(1);
        assertThat(alphaResult.getTotalScoreSum()).isEqualByComparingTo("240.00");
        assertThat(alphaResult.getTeamAverageScore()).isEqualByComparingTo("60.00");
        assertThat(alphaResult.isMeetsQualifyingMark()).isFalse();

        assertThat(betaResult.getTotalRegisteredMembers()).isEqualTo(3);
        assertThat(betaResult.getAbsentMembersCount()).isZero();
        assertThat(betaResult.getTeamAverageScore()).isEqualByComparingTo("80.00");
        assertThat(betaResult.isMeetsQualifyingMark()).isTrue();

        // Qualifying threshold must NOT auto-shortlist Team Beta
        assertThat(teamPhaseStatusRepository.findByTeamIdAndPhaseId(beta.getId(), round2.getId())).isEmpty();
        assertThat(scoringAndShortlistService.isParticipantEligibleForPhase(
            beta.getParticipants().getFirst().getId(),
            PhaseCode.ROUND_2
        )).isFalse();

        // Admin manually shortlists Team Alpha despite average < 65, and rejects Team Beta despite average >= 65
        scoringAndShortlistService.applyManualShortlistDecision(
            alpha,
            round1,
            round2,
            true,
            admin,
            alphaResult.getTeamAverageScore(),
            quiz.getQualifyingMark(),
            "Strong individual scores despite 1 absent member"
        );
        scoringAndShortlistService.applyManualShortlistDecision(
            beta,
            round1,
            round2,
            false,
            admin,
            betaResult.getTeamAverageScore(),
            quiz.getQualifyingMark(),
            "Not shortlisted after manual review"
        );

        // Team-level Round 2 eligibility propagates to ALL registered members of Team Alpha (including absent member)
        for (Participant alphaMember : alpha.getParticipants()) {
            assertThat(scoringAndShortlistService.isParticipantEligibleForPhase(
                alphaMember.getId(),
                PhaseCode.ROUND_2
            )).isTrue();
        }
        for (Participant betaMember : beta.getParticipants()) {
            assertThat(scoringAndShortlistService.isParticipantEligibleForPhase(
                betaMember.getId(),
                PhaseCode.ROUND_2
            )).isFalse();
        }

        List<PhaseShortlistDecision> alphaDecisions = shortlistDecisionRepository.findByTeamIdOrderByDecidedAtDesc(alpha.getId());
        assertThat(alphaDecisions).hasSize(1);
        assertThat(alphaDecisions.getFirst().getDecision()).isEqualTo(ShortlistDecisionType.SHORTLISTED);

        // Leaderboard ordering & Round 2 submission foundation
        List<TeamQuizResult> leaderboard =
            teamQuizResultRepository.findByQuizIdOrderByTeamAverageScoreDescTotalScoreSumDescCalculatedAtAsc(quiz.getId());
        assertThat(leaderboard).extracting(r -> r.getTeam().getTeamName())
            .containsExactly("Team Beta", "Team Alpha");

        PhaseSubmission submission = new PhaseSubmission();
        submission.setPhase(round2);
        submission.setTeam(alpha);
        submission.setSubmittedByParticipant(alpha.getParticipants().getFirst());
        submission.setTitle("Autonomous Fluid Valve");
        submission.setStatus(PhaseSubmissionStatus.SUBMITTED);
        submission.setSubmittedAt(OffsetDateTime.now(ZoneOffset.UTC));
        phaseSubmissionRepository.saveAndFlush(submission);

        assertThat(phaseSubmissionRepository.findByPhaseIdAndTeamId(round2.getId(), alpha.getId())).isPresent();
    }

    private Admin createAdmin(String username) {
        Admin admin = new Admin();
        admin.setUsername(username);
        admin.setPasswordHash("$2a$12$dummyHashForRepositoryTest1234567890123456789012");
        admin.setActive(true);
        return adminRepository.saveAndFlush(admin);
    }

    private CompetitionPhase createPhase(PhaseCode code, int order, String title, Admin admin) {
        CompetitionPhase phase = new CompetitionPhase();
        phase.setPhaseCode(code);
        phase.setDisplayOrder(order);
        phase.setTitle(title);
        phase.setTimezone("Asia/Kolkata");
        phase.setStatus(PhaseStatus.OPEN);
        phase.setEnabled(true);
        phase.setCreatedByAdmin(admin);
        phase.setUpdatedByAdmin(admin);
        return phase;
    }

    private Quiz createQuiz(CompetitionPhase phase, Admin admin, BigDecimal qualifyingMark) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        Quiz quiz = new Quiz();
        quiz.setPhase(phase);
        quiz.setTitle("Engineering Olympiad 2027");
        quiz.setStatus(QuizStatus.OPEN);
        quiz.setDurationMinutes(45);
        quiz.setOpenAt(now.minusHours(1));
        quiz.setCloseAt(now.plusHours(3));
        quiz.setTotalMarks(new BigDecimal("100.00"));
        quiz.setDefaultMarksPerQuestion(new BigDecimal("4.00"));
        quiz.setQualifyingMark(qualifyingMark);
        quiz.setNegativeMarkingEnabled(false);
        quiz.setDefaultNegativeMarks(BigDecimal.ZERO);
        quiz.setMaxAttempts(1);
        quiz.setCreatedByAdmin(admin);
        quiz.setUpdatedByAdmin(admin);
        return quiz;
    }

    private QuizQuestion buildQuestion(Quiz quiz, QuizImport quizImport, int order, String text, String hash) {
        QuizQuestion question = new QuizQuestion();
        question.setQuiz(quiz);
        question.setQuizImport(quizImport);
        question.setQuestionOrder(order);
        question.setCategory("Fluid Mechanics");
        question.setQuestionType(QuestionType.SINGLE_CHOICE);
        question.setQuestionText(text);
        question.setQuestionHash(hash);
        question.setMarks(new BigDecimal("4.00"));
        question.setNegativeMarks(BigDecimal.ZERO);
        question.setExplanation("Confidential explanation");

        for (OptionLabel label : OptionLabel.values()) {
            QuizQuestionOption option = new QuizQuestionOption();
            option.setOptionLabel(label);
            option.setOptionOrder(label.getDefaultOrder());
            option.setOptionText("Option " + label.name());
            option.setCorrect(label == OptionLabel.B);
            question.addOption(option);
        }
        return question;
    }

    private Team createTeam(String regId, String teamName, int size) {
        Team team = new Team();
        team.setTeamRegistrationId(regId);
        team.setTeamName(teamName);
        team.setCollegeName("Sri Eshwar College of Engineering");
        team = teamRepository.saveAndFlush(team);

        for (int i = 0; i < size; i++) {
            Participant p = new Participant();
            p.setTeam(team);
            p.setFullName(teamName + " Member " + (i + 1));
            p.setEmail(regId.toLowerCase() + "_m" + i + "@sece.ac.in");
            p.setPhone("987654321" + i);
            p.setDepartment("Mechanical");
            p.setPasswordHash("$2a$12$dummyParticipantHash1234567890123456789012345");
            p.setRole(i == 0 ? ParticipantRole.LEADER : ParticipantRole.MEMBER);
            p = participantRepository.saveAndFlush(p);
            team.addParticipant(p);
        }
        return team;
    }

    private void recordCompletedAttempt(Quiz quiz, Team team, Participant participant, BigDecimal score) {
        OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(30);
        QuizAttempt attempt = new QuizAttempt();
        attempt.setQuiz(quiz);
        attempt.setTeam(team);
        attempt.setParticipant(participant);
        attempt.setAttemptNumber(1);
        attempt.setStatus(QuizAttemptStatus.SUBMITTED);
        attempt.setStartedAt(start);
        attempt.setDurationMinutesSnapshot(45);
        attempt.setDeadlineAt(start.plusMinutes(45));
        attempt.setSubmittedAt(start.plusMinutes(25));
        attempt.setScore(score);
        attempt.setMaxPossibleScore(new BigDecimal("100.00"));
        attemptRepository.saveAndFlush(attempt);
    }
}
