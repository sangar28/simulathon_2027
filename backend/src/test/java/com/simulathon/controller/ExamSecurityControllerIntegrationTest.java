package com.simulathon.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simulathon.dto.RecordSecurityEventRequest;
import com.simulathon.dto.SaveQuizAnswerRequest;
import com.simulathon.entity.Admin;
import com.simulathon.entity.CompetitionPhase;
import com.simulathon.entity.ExamViolationPolicy;
import com.simulathon.entity.OptionLabel;
import com.simulathon.entity.Participant;
import com.simulathon.entity.ParticipantRole;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.PhaseStatus;
import com.simulathon.entity.QuestionType;
import com.simulathon.entity.Quiz;
import com.simulathon.entity.QuizAttempt;
import com.simulathon.entity.QuizAttemptEvent;
import com.simulathon.entity.QuizAttemptEventType;
import com.simulathon.entity.QuizAttemptStatus;
import com.simulathon.entity.QuizQuestion;
import com.simulathon.entity.QuizQuestionOption;
import com.simulathon.entity.QuizStatus;
import com.simulathon.entity.Team;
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
import com.simulathon.security.JwtService;
import com.simulathon.service.QuizQuestionDomainService;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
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
    "DB_URL=jdbc:h2:mem:exam_security_integration;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "DB_USERNAME=sa",
    "DB_PASSWORD=",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false",
    "app.quiz.expiry-sweeper.enabled=false",
    "app.quiz.security-settings.rate-limit-enabled=true",
    "app.quiz.security-settings.max-events-per-minute-per-attempt=5",
    "app.quiz.security-settings.duplicate-window-seconds=2",
    "app.security.jwt.secret=simulathon-test-jwt-signing-key-minimum-64-bytes-long-for-security!"
})
class ExamSecurityControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private AdminRepository adminRepository;

    @Autowired
    private CompetitionPhaseRepository phaseRepository;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private ParticipantRepository participantRepository;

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

    private Admin admin;
    private String adminToken;
    private CompetitionPhase round1Phase;
    private Team alphaTeam;
    private Participant alphaLeader;
    private Participant alphaMember;
    private String alphaLeaderToken;
    private String alphaMemberToken;

    @BeforeEach
    void setUp() {
        teamQuizResultRepository.deleteAll();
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
        admin.setUsername("exam_security_admin");
        admin.setPasswordHash("$2a$12$dummyAdminHashForExamSecurityTest123456789012");
        admin.setActive(true);
        admin = adminRepository.saveAndFlush(admin);
        adminToken = jwtService.generateAdminToken(admin);

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        round1Phase = new CompetitionPhase();
        round1Phase.setPhaseCode(PhaseCode.ROUND_1);
        round1Phase.setDisplayOrder(1);
        round1Phase.setTitle("Engineering Olympiad");
        round1Phase.setTimezone("Asia/Kolkata");
        round1Phase.setStatus(PhaseStatus.OPEN);
        round1Phase.setEnabled(true);
        round1Phase.setStartAt(now.minusHours(1));
        round1Phase.setEndAt(now.plusHours(5));
        round1Phase.setCreatedByAdmin(admin);
        round1Phase = phaseRepository.saveAndFlush(round1Phase);

        alphaTeam = new Team();
        alphaTeam.setTeamRegistrationId("TH27-SIM-0501");
        alphaTeam.setTeamName("Vector Dynamics");
        alphaTeam.setCollegeName("PSG College of Technology");
        alphaTeam = teamRepository.saveAndFlush(alphaTeam);

        alphaLeader = createParticipant(alphaTeam, "Leader User", "sec_leader@psgtech.ac.in", ParticipantRole.LEADER);
        alphaMember = createParticipant(alphaTeam, "Member User", "sec_member@psgtech.ac.in", ParticipantRole.MEMBER);
        alphaLeaderToken = jwtService.generateParticipantToken(alphaLeader, alphaTeam);
        alphaMemberToken = jwtService.generateParticipantToken(alphaMember, alphaTeam);
    }

    @Test
    void enforcesOwnershipInvalidTypesDuplicatesRateLimitAndAdminReviewExposure() throws Exception {
        Quiz quiz = createExamQuiz(3, ExamViolationPolicy.FLAG_FOR_REVIEW);
        QuizQuestion q1 = questionRepository.findByQuizIdAndActiveTrueOrderByQuestionOrderAsc(quiz.getId()).getFirst();

        MvcResult startRes = mockMvc.perform(
                post("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.fullscreenRequired").value(true))
            .andExpect(jsonPath("$.maxPermittedViolations").value(3))
            .andExpect(jsonPath("$.violationResponsePolicy").value("FLAG_FOR_REVIEW"))
            .andReturn();
        UUID attemptId = UUID.fromString(
            objectMapper.readTree(startRes.getResponse().getContentAsString()).get("attemptId").asText()
        );

        // Save correct answer (+4.00) so we can verify violation tracking never alters score
        UUID correctOptionId = q1.getOptions().stream()
            .filter(o -> o.getOptionLabel() == OptionLabel.B)
            .findFirst()
            .orElseThrow()
            .getId();
        mockMvc.perform(
                put("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attemptId + "/answers")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new SaveQuizAnswerRequest(q1.getId(), correctOptionId)))
            )
            .andExpect(status().isOk());

        // Another participant (alphaMember) cannot report events on alphaLeader's attempt -> 403
        mockMvc.perform(
                post("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attemptId + "/security-events")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaMemberToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new RecordSecurityEventRequest(QuizAttemptEventType.TAB_SWITCH, "spoof", null)
                    ))
            )
            .andExpect(status().isForbidden());

        // Disallowed lifecycle spoofing (ATTEMPT_SUBMITTED) -> 400
        mockMvc.perform(
                post("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attemptId + "/security-events")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new RecordSecurityEventRequest(QuizAttemptEventType.ATTEMPT_SUBMITTED, "spoof", null)
                    ))
            )
            .andExpect(status().isBadRequest());

        // Event #1: TAB_SWITCH with spoofed past clientTimestamp -> server occurredAt remains authoritative!
        OffsetDateTime spoofedPast = OffsetDateTime.now(ZoneOffset.UTC).minusDays(10);
        mockMvc.perform(
                post("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attemptId + "/security-events")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new RecordSecurityEventRequest(QuizAttemptEventType.TAB_SWITCH, "tab_hidden", spoofedPast)
                    ))
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.recorded").value(true))
            .andExpect(jsonPath("$.severity").value("WARN"))
            .andExpect(jsonPath("$.violationCount").value(1))
            .andExpect(jsonPath("$.tabSwitchCount").value(1))
            .andExpect(jsonPath("$.flaggedForReview").value(false));

        // Immediate duplicate TAB_SWITCH within 2s duplicate window -> suppressed (recorded=false, count unchanged)
        mockMvc.perform(
                post("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attemptId + "/security-events")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new RecordSecurityEventRequest(QuizAttemptEventType.TAB_SWITCH, "duplicate", null)
                    ))
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.recorded").value(false))
            .andExpect(jsonPath("$.violationCount").value(1))
            .andExpect(jsonPath("$.tabSwitchCount").value(1));

        // Event #2: FULLSCREEN_EXIT -> serious warning ALERT, count=2
        mockMvc.perform(
                post("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attemptId + "/security-events")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new RecordSecurityEventRequest(QuizAttemptEventType.FULLSCREEN_EXIT, "esc_pressed", null)
                    ))
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.recorded").value(true))
            .andExpect(jsonPath("$.severity").value("ALERT"))
            .andExpect(jsonPath("$.violationCount").value(2))
            .andExpect(jsonPath("$.fullscreenExitCount").value(1))
            .andExpect(jsonPath("$.flaggedForReview").value(false));

        // Event #3: COPY_ATTEMPT -> thresholdReached=true (3/3) -> flaggedForReview=true, status still IN_PROGRESS
        mockMvc.perform(
                post("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attemptId + "/security-events")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new RecordSecurityEventRequest(QuizAttemptEventType.COPY_ATTEMPT, "copy_shortcut", null)
                    ))
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.recorded").value(true))
            .andExpect(jsonPath("$.violationCount").value(3))
            .andExpect(jsonPath("$.thresholdReached").value(true))
            .andExpect(jsonPath("$.flaggedForReview").value(true))
            .andExpect(jsonPath("$.attemptStatus").value("IN_PROGRESS"));

        // Event #4: CONTEXT_MENU_ATTEMPT (5th rate-limited request) succeeds cleanly
        mockMvc.perform(
                post("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attemptId + "/security-events")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new RecordSecurityEventRequest(QuizAttemptEventType.CONTEXT_MENU_ATTEMPT, "context_menu", null)
                    ))
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.violationCount").value(4));

        // 6th security-event request in same 60s window exceeds max-events-per-minute=5 -> 429 Too Many Requests
        mockMvc.perform(
                post("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attemptId + "/security-events")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new RecordSecurityEventRequest(QuizAttemptEventType.PASTE_ATTEMPT, "burst", null)
                    ))
            )
            .andExpect(status().isTooManyRequests());

        // Event history is immutable: DELETE/PUT are not exposed for participant tokens
        mockMvc.perform(
                delete("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attemptId + "/security-events")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
            )
            .andExpect(status().isMethodNotAllowed());

        // Submit quiz normally -> score (+4.00) must NOT be penalized by violation events
        mockMvc.perform(
                post("/api/v1/participant/quizzes/" + quiz.getId() + "/attempts/" + attemptId + "/submit")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("SUBMITTED"))
            .andExpect(jsonPath("$.score").value(4.0));

        // Verify persisted server occurredAt ignored spoofed past timestamp
        List<QuizAttemptEvent> events = eventRepository.findByAttemptIdOrderByOccurredAtAsc(attemptId);
        QuizAttemptEvent tabEvent = events.stream()
            .filter(e -> e.getEventType() == QuizAttemptEventType.TAB_SWITCH)
            .findFirst()
            .orElseThrow();
        assertThat(tabEvent.getOccurredAt()).isAfter(OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(5));

        // Admin review endpoint exposes security counts, flag, and full chronological timeline; participant gets 403
        mockMvc.perform(
                get("/api/v1/admin/quizzes/" + quiz.getId() + "/teams/" + alphaTeam.getId() + "/attempts")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
            )
            .andExpect(status().isForbidden());

        mockMvc.perform(
                get("/api/v1/admin/quizzes/" + quiz.getId() + "/teams/" + alphaTeam.getId() + "/attempts")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalSecurityEvents").value(4))
            .andExpect(jsonPath("$.hasFlaggedAttempts").value(true))
            .andExpect(jsonPath("$.members[0].tabSwitchCount").value(1))
            .andExpect(jsonPath("$.members[0].fullscreenExitCount").value(1))
            .andExpect(jsonPath("$.members[0].flaggedForReview").value(true))
            .andExpect(jsonPath("$.members[0].attempts[0].score").value(4.0))
            .andExpect(jsonPath("$.members[0].attempts[0].securityEvents", hasSize(4)));
    }

    @Test
    void rejectsEventsOnSubmittedOrExpiredAttemptsAndSupportsAutoSubmitPolicy() throws Exception {
        Quiz autoQuiz = createExamQuiz(1, ExamViolationPolicy.AUTO_SUBMIT);
        MvcResult startRes = mockMvc.perform(
                post("/api/v1/participant/quizzes/" + autoQuiz.getId() + "/attempts")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
            )
            .andExpect(status().isCreated())
            .andReturn();
        UUID attemptId = UUID.fromString(
            objectMapper.readTree(startRes.getResponse().getContentAsString()).get("attemptId").asText()
        );

        // Violation #1 reaches threshold 1 with policy=AUTO_SUBMIT -> auto-submits immediately
        mockMvc.perform(
                post("/api/v1/participant/quizzes/" + autoQuiz.getId() + "/attempts/" + attemptId + "/security-events")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new RecordSecurityEventRequest(QuizAttemptEventType.TAB_SWITCH, "threshold_hit", null)
                    ))
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.thresholdReached").value(true))
            .andExpect(jsonPath("$.autoSubmitted").value(true))
            .andExpect(jsonPath("$.attemptStatus").value("AUTO_SUBMITTED"));

        // Further events on completed/auto-submitted attempt are rejected with 409 Conflict
        mockMvc.perform(
                post("/api/v1/participant/quizzes/" + autoQuiz.getId() + "/attempts/" + attemptId + "/security-events")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaLeaderToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new RecordSecurityEventRequest(QuizAttemptEventType.FULLSCREEN_EXIT, "after_submit", null)
                    ))
            )
            .andExpect(status().isConflict());

        // Member starts an attempt whose deadline expires -> reporting event triggers lazy expiry and 409 Conflict
        MvcResult memberStart = mockMvc.perform(
                post("/api/v1/participant/quizzes/" + autoQuiz.getId() + "/attempts")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaMemberToken)
            )
            .andExpect(status().isCreated())
            .andReturn();
        UUID memberAttemptId = UUID.fromString(
            objectMapper.readTree(memberStart.getResponse().getContentAsString()).get("attemptId").asText()
        );
        QuizAttempt expiredAttempt = attemptRepository.findById(memberAttemptId).orElseThrow();
        OffsetDateTime pastDeadline = OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(15);
        expiredAttempt.setStartedAt(pastDeadline.minusMinutes(20));
        expiredAttempt.setDeadlineAt(pastDeadline);
        attemptRepository.saveAndFlush(expiredAttempt);

        mockMvc.perform(
                post("/api/v1/participant/quizzes/" + autoQuiz.getId() + "/attempts/" + memberAttemptId + "/security-events")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaMemberToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new RecordSecurityEventRequest(QuizAttemptEventType.WINDOW_BLUR, "late_event", null)
                    ))
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message").value(containsString("expired")));
    }

    private Participant createParticipant(Team team, String name, String email, ParticipantRole role) {
        Participant p = new Participant();
        p.setTeam(team);
        p.setFullName(name);
        p.setEmail(email);
        p.setPhone("987659990" + (role == ParticipantRole.LEADER ? "1" : "2"));
        p.setDepartment("Mechanical");
        p.setPasswordHash("$2a$12$dummyHashForExamParticipant123456789012345");
        p.setRole(role);
        p = participantRepository.saveAndFlush(p);
        team.addParticipant(p);
        return p;
    }

    private Quiz createExamQuiz(int maxViolations, ExamViolationPolicy policy) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        Quiz quiz = new Quiz();
        quiz.setPhase(round1Phase);
        quiz.setTitle("Secure Olympiad Quiz " + policy);
        quiz.setStatus(QuizStatus.OPEN);
        quiz.setDurationMinutes(30);
        quiz.setOpenAt(now.minusMinutes(10));
        quiz.setCloseAt(now.plusHours(2));
        quiz.setTotalMarks(new BigDecimal("4.00"));
        quiz.setDefaultMarksPerQuestion(new BigDecimal("4.00"));
        quiz.setQualifyingMark(new BigDecimal("2.00"));
        quiz.setMaxAttempts(1);
        quiz.setResultsVisibleImmediately(true);
        quiz.setFullscreenRequired(true);
        quiz.setTabSwitchWarningsEnabled(true);
        quiz.setMaxPermittedViolations(maxViolations);
        quiz.setViolationResponsePolicy(policy);
        quiz.setCreatedByAdmin(admin);
        quiz.setUpdatedByAdmin(admin);
        quiz = quizRepository.saveAndFlush(quiz);

        QuizQuestion q = new QuizQuestion();
        q.setQuiz(quiz);
        q.setQuestionOrder(1);
        q.setCategory("Mechanics");
        q.setQuestionType(QuestionType.SINGLE_CHOICE);
        q.setQuestionText("Which unit measures torque?");
        q.setQuestionHash(questionDomainService.computeQuestionHash("Which unit measures torque?"));
        q.setMarks(new BigDecimal("4.00"));
        q.setNegativeMarks(BigDecimal.ZERO);
        for (OptionLabel label : OptionLabel.values()) {
            QuizQuestionOption opt = new QuizQuestionOption();
            opt.setOptionLabel(label);
            opt.setOptionOrder(label.getDefaultOrder());
            opt.setOptionText("Option " + label.name());
            opt.setCorrect(label == OptionLabel.B);
            q.addOption(opt);
        }
        questionRepository.saveAndFlush(q);
        return quiz;
    }
}
