package com.simulathon.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simulathon.dto.SaveQuizAnswerRequest;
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
import com.simulathon.entity.QuizAttemptEventType;
import com.simulathon.entity.QuizAttemptStatus;
import com.simulathon.entity.QuizQuestion;
import com.simulathon.entity.QuizQuestionOption;
import com.simulathon.entity.QuizStatus;
import com.simulathon.entity.Team;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import com.simulathon.entity.TeamPhaseStatus;
import com.simulathon.entity.TeamQuizResult;
import com.simulathon.repository.AdminRepository;
import com.simulathon.repository.CompetitionPhaseRepository;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.QuizAttemptAnswerRepository;
import com.simulathon.repository.QuizAttemptEventRepository;
import com.simulathon.repository.QuizAttemptRepository;
import com.simulathon.repository.QuizQuestionRepository;
import com.simulathon.repository.QuizRepository;
import com.simulathon.repository.TeamPhaseStatusRepository;
import com.simulathon.repository.TeamQuizResultRepository;
import com.simulathon.repository.TeamRepository;
import com.simulathon.security.JwtService;
import com.simulathon.service.QuizAttemptExpiryService;
import com.simulathon.service.QuizQuestionDomainService;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "DB_URL=jdbc:h2:mem:participant_quiz_integration;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "DB_USERNAME=sa",
    "DB_PASSWORD=",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false",
    "app.quiz.expiry-sweeper.enabled=false",
    "app.security.jwt.secret=simulathon-test-jwt-signing-key-minimum-64-bytes-long-for-security!"
})
class ParticipantQuizControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtService jwtService;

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
    private TeamPhaseStatusRepository teamPhaseStatusRepository;

    @Autowired
    private QuizQuestionDomainService questionDomainService;

    @Autowired
    private QuizAttemptExpiryService expiryService;

    private Admin admin;
    private CompetitionPhase round1Phase;
    private CompetitionPhase round2Phase;
    private Team alphaTeam;
    private Team betaTeam;
    private Participant alphaLeader;
    private Participant alphaMember;
    private Participant betaLeader;
    private String adminToken;
    private String alphaLeaderToken;
    private String alphaMemberToken;
    private String betaLeaderToken;

    @BeforeEach
    void setUp() {
        teamQuizResultRepository.deleteAll();
        teamPhaseStatusRepository.deleteAll();
        eventRepository.deleteAll();
        answerRepository.deleteAll();
        attemptRepository.deleteAll();
        questionRepository.deleteAll();
        quizRepository.deleteAll();
        phaseRepository.deleteAll();
        participantRepository.deleteAll();
        teamRepository.deleteAll();
        adminRepository.deleteAll();

        admin = new Admin();
        admin.setUsername("controller_admin");
        admin.setPasswordHash("$2a$12$dummyAdminHashForParticipantQuizTest123456789012345");
        admin.setActive(true);
        admin = adminRepository.saveAndFlush(admin);
        adminToken = jwtService.generateAdminToken(admin);

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        round1Phase = new CompetitionPhase();
        round1Phase.setPhaseCode(PhaseCode.ROUND_1);
        round1Phase.setDisplayOrder(1);
        round1Phase.setTitle("Round 1 Olympiad");
        round1Phase.setTimezone("Asia/Kolkata");
        round1Phase.setStatus(PhaseStatus.OPEN);
        round1Phase.setEnabled(true);
        round1Phase.setStartAt(now.minusHours(2));
        round1Phase.setEndAt(now.plusHours(6));
        round1Phase.setCreatedByAdmin(admin);
        round1Phase = phaseRepository.saveAndFlush(round1Phase);

        round2Phase = new CompetitionPhase();
        round2Phase.setPhaseCode(PhaseCode.ROUND_2);
        round2Phase.setDisplayOrder(2);
        round2Phase.setTitle("Round 2 Design");
        round2Phase.setTimezone("Asia/Kolkata");
        round2Phase.setStatus(PhaseStatus.SCHEDULED);
        round2Phase.setEnabled(true);
        round2Phase.setCreatedByAdmin(admin);
        round2Phase = phaseRepository.saveAndFlush(round2Phase);

        alphaTeam = createTeam("TH27-SIM-0101", "Alpha Dynamics", 4);
        alphaLeader = alphaTeam.getParticipants().get(0);
        alphaMember = alphaTeam.getParticipants().get(1);
        alphaLeaderToken = jwtService.generateParticipantToken(alphaLeader, alphaTeam);
        alphaMemberToken = jwtService.generateParticipantToken(alphaMember, alphaTeam);

        betaTeam = createTeam("TH27-SIM-0102", "Beta Fluidics", 3);
        betaLeader = betaTeam.getParticipants().get(0);
        betaLeaderToken = jwtService.generateParticipantToken(betaLeader, betaTeam);
    }

    @Test
    void enforcesAuthenticationEligibilityAndQuizAvailabilityWindows() throws Exception {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        Quiz openQuiz = createQuizWithQuestions(
            round1Phase,
            "Round 1 Core",
            QuizStatus.OPEN,
            now.minusHours(1),
            now.plusHours(3),
            45,
            1,
            true,
            false,
            new BigDecimal("5.00")
        );
        Quiz futureQuiz = createQuizWithQuestions(
            round1Phase,
            "Future Quiz",
            QuizStatus.OPEN,
            now.plusHours(1),
            now.plusHours(3),
            45,
            1,
            false,
            false,
            new BigDecimal("5.00")
        );
        Quiz closedQuiz = createQuizWithQuestions(
            round1Phase,
            "Closed Quiz",
            QuizStatus.OPEN,
            now.minusHours(4),
            now.minusMinutes(5),
            45,
            1,
            false,
            false,
            new BigDecimal("5.00")
        );
        Quiz draftQuiz = createQuizWithQuestions(
            round1Phase,
            "Hidden Draft Quiz",
            QuizStatus.DRAFT,
            now.minusHours(1),
            now.plusHours(2),
            45,
            1,
            false,
            false,
            new BigDecimal("5.00")
        );

        // Unauthenticated and admin tokens rejected on participant endpoints
        mockMvc.perform(get("/api/v1/participant/quizzes"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(
                get("/api/v1/participant/quizzes")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isForbidden());

        // Draft quiz is hidden from list & direct lookup
        mockMvc.perform(
                get("/api/v1/participant/quizzes")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(3)));

        mockMvc.perform(
                get("/api/v1/participant/quizzes/" + draftQuiz.getId())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
            )
            .andExpect(status().isNotFound());

        // Future and closed quizzes cannot be started
        mockMvc.perform(
                post("/api/v1/participant/quizzes/" + futureQuiz.getId() + "/attempts")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(containsString("not opened yet")));

        mockMvc.perform(
                post("/api/v1/participant/quizzes/" + closedQuiz.getId() + "/attempts")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(containsString("closed")));

        // Mark Beta team as NOT_ELIGIBLE for Round 1 -> ineligible participant blocked (403)
        TeamPhaseStatus ineligible = new TeamPhaseStatus();
        ineligible.setTeam(betaTeam);
        ineligible.setPhase(round1Phase);
        ineligible.setEligibilityStatus(TeamPhaseEligibilityStatus.NOT_ELIGIBLE);
        teamPhaseStatusRepository.saveAndFlush(ineligible);

        mockMvc.perform(
                get("/api/v1/participant/quizzes/" + openQuiz.getId())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaLeaderToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.eligible").value(false))
            .andExpect(jsonPath("$.canStartNewAttempt").value(false));

        mockMvc.perform(
                post("/api/v1/participant/quizzes/" + openQuiz.getId() + "/attempts")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaLeaderToken)
            )
            .andExpect(status().isForbidden());
    }

    @Test
    void enforcesRandomizedOrderPersistenceAnswerValidationParticipantIsolationAndDeadlineCap() throws Exception {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        // Remaining close window = 20 min < duration 60 min => deadline must cap at quiz.closeAt
        OffsetDateTime closeAt = now.plusMinutes(20);
        Quiz quiz = createQuizWithQuestions(
            round1Phase,
            "Randomized Olympiad",
            QuizStatus.OPEN,
            now.minusMinutes(10),
            closeAt,
            60,
            1,
            true,
            false,
            new BigDecimal("6.00")
        );

        MvcResult startResult = mockMvc.perform(
                post("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.attemptNumber").value(1))
            .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
            .andExpect(jsonPath("$.questions", hasSize(3)))
            .andReturn();

        String startJson = startResult.getResponse().getContentAsString();
        assertNoCorrectAnswerLeak(startJson);

        JsonNode startNode = objectMapper.readTree(startJson);
        UUID attemptId = UUID.fromString(startNode.get("attemptId").asText());
        OffsetDateTime storedDeadline = OffsetDateTime.parse(startNode.get("deadlineAt").asText());
        assertThat(storedDeadline).isEqualTo(closeAt);

        // Fetch active attempt & confirm identical randomized question + option order
        MvcResult activeResult = mockMvc.perform(
                get("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/active")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
            )
            .andExpect(status().isOk())
            .andReturn();
        String activeJson = activeResult.getResponse().getContentAsString();
        assertNoCorrectAnswerLeak(activeJson);
        JsonNode activeNode = objectMapper.readTree(activeJson);

        for (int i = 0; i < 3; i++) {
            assertThat(activeNode.get("questions").get(i).get("questionId").asText())
                .isEqualTo(startNode.get("questions").get(i).get("questionId").asText());
            for (int j = 0; j < 4; j++) {
                assertThat(activeNode.get("questions").get(i).get("options").get(j).get("id").asText())
                    .isEqualTo(startNode.get("questions").get(i).get("options").get(j).get("id").asText());
            }
        }

        // Another participant (even on the same team OR another team) CANNOT read, edit, or submit alphaLeader's attempt
        mockMvc.perform(
                get("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attemptId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaMemberToken)
            )
            .andExpect(status().isForbidden());

        UUID q0Id = UUID.fromString(startNode.get("questions").get(0).get("questionId").asText());
        UUID q0Opt0Id = UUID.fromString(startNode.get("questions").get(0).get("options").get(0).get("id").asText());
        UUID q1Opt0Id = UUID.fromString(startNode.get("questions").get(1).get("options").get(0).get("id").asText());

        mockMvc.perform(
                put("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attemptId + "/answers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaLeaderToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new SaveQuizAnswerRequest(q0Id, q0Opt0Id)))
            )
            .andExpect(status().isForbidden());

        mockMvc.perform(
                post("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attemptId + "/submit")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaMemberToken)
            )
            .andExpect(status().isForbidden());

        // Reject option belonging to a different question (q1Opt0Id sent for q0Id)
        mockMvc.perform(
                put("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attemptId + "/answers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new SaveQuizAnswerRequest(q0Id, q1Opt0Id)))
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(containsString("does not belong")));

        // Reject question not in this attempt
        mockMvc.perform(
                put("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attemptId + "/answers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new SaveQuizAnswerRequest(UUID.randomUUID(), q0Opt0Id)))
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(containsString("does not belong")));

        // Valid answer save + idempotent repeat save + reload persistence
        mockMvc.perform(
                put("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attemptId + "/answers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new SaveQuizAnswerRequest(q0Id, q0Opt0Id)))
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.answeredCount").value(1));

        mockMvc.perform(
                put("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attemptId + "/answers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new SaveQuizAnswerRequest(q0Id, q0Opt0Id)))
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.answeredCount").value(1));

        mockMvc.perform(
                get("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attemptId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.answeredCount").value(1))
            .andExpect(jsonPath("$.questions[0].selectedOptionId").value(q0Opt0Id.toString()));
    }

    @Test
    void handlesConcurrentAttemptStartSafelyWithoutDuplicateAttempts() throws Exception {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        Quiz quiz = createQuizWithQuestions(
            round1Phase,
            "Concurrency Test Quiz",
            QuizStatus.OPEN,
            now.minusMinutes(5),
            now.plusHours(2),
            30,
            1,
            true,
            false,
            new BigDecimal("4.00")
        );

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        try {
            Callable<Integer> startTask = () -> {
                ready.countDown();
                go.await();
                return mockMvc.perform(
                        post("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
                    )
                    .andReturn()
                    .getResponse()
                    .getStatus();
            };

            Future<Integer> f1 = pool.submit(startTask);
            Future<Integer> f2 = pool.submit(startTask);
            ready.await();
            go.countDown();

            List<Integer> statuses = List.of(f1.get(), f2.get());
            assertThat(statuses).containsExactlyInAnyOrder(201, 409);
            assertThat(attemptRepository.countByQuizIdAndParticipantId(quiz.getId(), alphaLeader.getId())).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void gradesManualSubmissionCalculatesHighestAttemptTeamAverageAndGuardsShortlisting() throws Exception {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        // 3 questions x 4.00 marks = 12.00 max, negative marking 1.00, maxAttempts = 2, qualifying = 2.00
        Quiz quiz = createQuizWithQuestions(
            round1Phase,
            "Multi-Attempt Olympiad",
            QuizStatus.OPEN,
            now.minusMinutes(10),
            now.plusHours(2),
            45,
            2,
            false,
            false,
            new BigDecimal("2.00")
        );
        List<QuizQuestion> questions = questionRepository.findByQuizIdAndActiveTrueOrderByQuestionOrderAsc(quiz.getId());

        // Attempt 1 by alphaLeader: 2 correct (+8), 1 wrong (-1) => score = 7.00
        UUID attempt1Id = startAttemptAndGetId(quiz.getId(), alphaLeaderToken);
        saveAnswerForQuestion(quiz.getId(), attempt1Id, alphaLeaderToken, questions.get(0), OptionLabel.B); // correct (+4)
        saveAnswerForQuestion(quiz.getId(), attempt1Id, alphaLeaderToken, questions.get(1), OptionLabel.B); // correct (+4)
        saveAnswerForQuestion(quiz.getId(), attempt1Id, alphaLeaderToken, questions.get(2), OptionLabel.A); // wrong (-1)

        // Manual submit (resultsVisibleImmediately = false => score redacted in receipt)
        MvcResult submit1 = mockMvc.perform(
                post("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attempt1Id + "/submit")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("SUBMITTED"))
            .andExpect(jsonPath("$.resultsAvailable").value(false))
            .andExpect(jsonPath("$.score").doesNotExist())
            .andReturn();
        assertNoCorrectAnswerLeak(submit1.getResponse().getContentAsString());

        // Duplicate submit is idempotent (still 1 ATTEMPT_SUBMITTED event)
        mockMvc.perform(
                post("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attempt1Id + "/submit")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("SUBMITTED"));
        assertThat(eventRepository.countByAttemptIdAndEventType(attempt1Id, QuizAttemptEventType.ATTEMPT_SUBMITTED))
            .isEqualTo(1);

        // Reject answer edits after manual submission
        mockMvc.perform(
                put("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attempt1Id + "/answers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new SaveQuizAnswerRequest(questions.get(0).getId(), questions.get(0).getOptions().get(0).getId())
                    ))
            )
            .andExpect(status().isConflict());

        // Attempt 2 by alphaLeader scores LOWER: 1 correct (+4), 1 wrong (-1), 1 unanswered (0) => 3.00
        UUID attempt2Id = startAttemptAndGetId(quiz.getId(), alphaLeaderToken);
        saveAnswerForQuestion(quiz.getId(), attempt2Id, alphaLeaderToken, questions.get(0), OptionLabel.B); // +4
        saveAnswerForQuestion(quiz.getId(), attempt2Id, alphaLeaderToken, questions.get(1), OptionLabel.A); // -1
        mockMvc.perform(
                post("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attempt2Id + "/submit")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
            )
            .andExpect(status().isOk());

        // 3rd attempt blocked by maxAttempts = 2
        mockMvc.perform(
                post("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message").value(containsString("Maximum")));

        // alphaMember scores 5.00? Wait: 1 correct (+4) + 2 unanswered (0) => 4.00 via AUTO_SUBMITTED when expired!
        UUID memberAttemptId = startAttemptAndGetId(quiz.getId(), alphaMemberToken);
        saveAnswerForQuestion(quiz.getId(), memberAttemptId, alphaMemberToken, questions.get(0), OptionLabel.B); // +4

        // Simulate deadline expiry -> late answer save rejected (409) AND attempt lazily auto-submitted!
        QuizAttempt memberAttempt = attemptRepository.findById(memberAttemptId).orElseThrow();
        OffsetDateTime expiredDeadline = OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(10);
        memberAttempt.setStartedAt(expiredDeadline.minusMinutes(30));
        memberAttempt.setDeadlineAt(expiredDeadline);
        attemptRepository.saveAndFlush(memberAttempt);

        mockMvc.perform(
                put("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + memberAttemptId + "/answers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaMemberToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new SaveQuizAnswerRequest(questions.get(1).getId(), questions.get(1).getOptions().get(1).getId())
                    ))
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message").value(containsString("expired")));

        QuizAttempt reloadedMemberAttempt = attemptRepository.findById(memberAttemptId).orElseThrow();
        assertThat(reloadedMemberAttempt.getStatus()).isEqualTo(QuizAttemptStatus.AUTO_SUBMITTED);
        assertThat(reloadedMemberAttempt.getScore()).isEqualByComparingTo("4.00");

        // Team Alpha has 4 registered members: leader best=7.00, member=4.00, 2 absent=0 => avg = 11.00 / 4 = 2.75
        TeamQuizResult teamResult = teamQuizResultRepository.findByQuizIdAndTeamId(quiz.getId(), alphaTeam.getId())
            .orElseThrow();
        assertThat(teamResult.getTotalRegisteredMembers()).isEqualTo(4);
        assertThat(teamResult.getCompletedAttemptsCount()).isEqualTo(2);
        assertThat(teamResult.getAbsentMembersCount()).isEqualTo(2);
        assertThat(teamResult.getTotalScoreSum()).isEqualByComparingTo("11.00");
        assertThat(teamResult.getTeamAverageScore()).isEqualByComparingTo("2.75");
        assertThat(teamResult.isMeetsQualifyingMark()).isTrue();

        // Qualifying threshold (2.75 >= 2.00) must NOT automatically shortlist Alpha for Round 2
        assertThat(teamPhaseStatusRepository.findByTeamIdAndPhaseId(alphaTeam.getId(), round2Phase.getId())).isEmpty();

        // Result hidden before admin publishes
        mockMvc.perform(
                get("/api/v1/participant/quizzes/" + quiz.getId() + "/result")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.resultsAvailable").value(false))
            .andExpect(jsonPath("$.individualScore").doesNotExist());

        // Publish results -> participant sees highest attempt score (7.00), team avg (2.75), still NOT shortlisted!
        Quiz toPublish = quizRepository.findById(quiz.getId()).orElseThrow();
        toPublish.setResultsPublished(true);
        toPublish.setResultsPublishedAt(OffsetDateTime.now(ZoneOffset.UTC));
        quizRepository.saveAndFlush(toPublish);

        MvcResult resultView = mockMvc.perform(
                get("/api/v1/participant/quizzes/" + quiz.getId() + "/result")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.resultsAvailable").value(true))
            .andExpect(jsonPath("$.individualScore").value(7.0))
            .andExpect(jsonPath("$.teamAverageScore").value(2.75))
            .andExpect(jsonPath("$.meetsQualifyingMark").value(true))
            .andExpect(jsonPath("$.shortlistedForRound2").value(false))
            .andExpect(jsonPath("$.hasCompletedAttempt").value(true))
            .andExpect(jsonPath("$.totalRegisteredMembers").value(4))
            .andExpect(jsonPath("$.completedAttemptsCount").value(2))
            .andExpect(jsonPath("$.absentMembersCount").value(2))
            .andExpect(jsonPath("$.totalScoreSum").value(11.0))
            .andReturn();
        assertNoCorrectAnswerLeak(resultView.getResponse().getContentAsString());
    }

    @Test
    void scheduledExpirySweeperAutoSubmitsExpiredActiveAttempts() throws Exception {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        Quiz quiz = createQuizWithQuestions(
            round1Phase,
            "Sweeper Quiz",
            QuizStatus.OPEN,
            now.minusMinutes(10),
            now.plusHours(2),
            30,
            1,
            false,
            true,
            new BigDecimal("2.00")
        );
        List<QuizQuestion> questions = questionRepository.findByQuizIdAndActiveTrueOrderByQuestionOrderAsc(quiz.getId());

        UUID attemptId = startAttemptAndGetId(quiz.getId(), alphaLeaderToken);
        saveAnswerForQuestion(quiz.getId(), attemptId, alphaLeaderToken, questions.get(0), OptionLabel.B);

        QuizAttempt active = attemptRepository.findById(attemptId).orElseThrow();
        OffsetDateTime expiredDeadline = OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(30);
        active.setStartedAt(expiredDeadline.minusMinutes(30));
        active.setDeadlineAt(expiredDeadline);
        attemptRepository.saveAndFlush(active);

        expiryService.sweepExpiredAttempts();

        QuizAttempt finalized = attemptRepository.findById(attemptId).orElseThrow();
        assertThat(finalized.getStatus()).isEqualTo(QuizAttemptStatus.AUTO_SUBMITTED);
        assertThat(finalized.isAutoSubmitted()).isTrue();
        assertThat(finalized.getScore()).isEqualByComparingTo("4.00");

        // Manual submit after auto-submit returns idempotently with same receipt
        mockMvc.perform(
                post("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attemptId + "/submit")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("AUTO_SUBMITTED"))
            .andExpect(jsonPath("$.autoSubmitted").value(true))
            .andExpect(jsonPath("$.score").value(4.0));
    }

    private UUID startAttemptAndGetId(UUID quizId, String token) throws Exception {
        MvcResult result = mockMvc.perform(
                post("/api/v1/participant/quizzes/" + quizId + "/attempts")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            )
            .andExpect(status().isCreated())
            .andReturn();
        return UUID.fromString(
            objectMapper.readTree(result.getResponse().getContentAsString()).get("attemptId").asText()
        );
    }

    private void saveAnswerForQuestion(
        UUID quizId,
        UUID attemptId,
        String token,
        QuizQuestion question,
        OptionLabel label
    ) throws Exception {
        UUID optionId = question.getOptions().stream()
            .filter(opt -> opt.getOptionLabel() == label)
            .findFirst()
            .orElseThrow()
            .getId();

        mockMvc.perform(
                put("/api/v1/participant/quizzes/" + quizId + "/attempts/" + attemptId + "/answers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new SaveQuizAnswerRequest(question.getId(), optionId)))
            )
            .andExpect(status().isOk());
    }

    private void assertNoCorrectAnswerLeak(String json) {
        String lower = json.toLowerCase();
        assertThat(lower)
            .doesNotContain("iscorrect")
            .doesNotContain("\"correct\"")
            .doesNotContain("correctoption")
            .doesNotContain("explanation")
            .doesNotContain("marksawarded")
            .doesNotContain("correctcount");
    }

    private Quiz createQuizWithQuestions(
        CompetitionPhase phase,
        String title,
        QuizStatus status,
        OffsetDateTime openAt,
        OffsetDateTime closeAt,
        int durationMinutes,
        int maxAttempts,
        boolean randomize,
        boolean resultsVisibleImmediately,
        BigDecimal qualifyingMark
    ) {
        Quiz quiz = new Quiz();
        quiz.setPhase(phase);
        quiz.setTitle(title);
        quiz.setInstructions("Read all engineering assumptions carefully.");
        quiz.setStatus(status);
        quiz.setDurationMinutes(durationMinutes);
        quiz.setOpenAt(openAt);
        quiz.setCloseAt(closeAt);
        quiz.setTotalMarks(new BigDecimal("12.00"));
        quiz.setDefaultMarksPerQuestion(new BigDecimal("4.00"));
        quiz.setQualifyingMark(qualifyingMark);
        quiz.setNegativeMarkingEnabled(true);
        quiz.setDefaultNegativeMarks(new BigDecimal("1.00"));
        quiz.setMaxAttempts(maxAttempts);
        quiz.setRandomizeQuestions(randomize);
        quiz.setRandomizeOptions(randomize);
        quiz.setZeroForUnanswered(true);
        quiz.setResultsVisibleImmediately(resultsVisibleImmediately);
        quiz.setCreatedByAdmin(admin);
        quiz.setUpdatedByAdmin(admin);
        quiz = quizRepository.saveAndFlush(quiz);

        List<QuizQuestion> created = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            String text = title + " - Engineering Question " + i;
            QuizQuestion q = new QuizQuestion();
            q.setQuiz(quiz);
            q.setQuestionOrder(i);
            q.setCategory("Thermodynamics");
            q.setQuestionType(QuestionType.SINGLE_CHOICE);
            q.setQuestionText(text);
            q.setQuestionHash(questionDomainService.computeQuestionHash(text));
            q.setMarks(new BigDecimal("4.00"));
            q.setNegativeMarks(new BigDecimal("1.00"));
            q.setExplanation("Secret explanation for question " + i);
            for (OptionLabel label : OptionLabel.values()) {
                QuizQuestionOption opt = new QuizQuestionOption();
                opt.setOptionLabel(label);
                opt.setOptionOrder(label.getDefaultOrder());
                opt.setOptionText(title + " Q" + i + " Option " + label.name());
                opt.setCorrect(label == OptionLabel.B);
                q.addOption(opt);
            }
            created.add(q);
        }
        questionRepository.saveAllAndFlush(created);
        return quiz;
    }

    private Team createTeam(String regId, String teamName, int size) {
        Team team = new Team();
        team.setTeamRegistrationId(regId);
        team.setTeamName(teamName);
        team.setCollegeName("PSG College of Technology");
        team = teamRepository.saveAndFlush(team);

        for (int i = 0; i < size; i++) {
            Participant p = new Participant();
            p.setTeam(team);
            p.setFullName(teamName + " Member " + (i + 1));
            p.setEmail(regId.toLowerCase() + "_u" + i + "@psgtech.ac.in");
            p.setPhone("987650000" + i);
            p.setDepartment("Mechanical");
            p.setPasswordHash("$2a$12$dummyHashForParticipant1234567890123456789012");
            p.setRole(i == 0 ? ParticipantRole.LEADER : ParticipantRole.MEMBER);
            p = participantRepository.saveAndFlush(p);
            team.addParticipant(p);
        }
        return team;
    }
}
