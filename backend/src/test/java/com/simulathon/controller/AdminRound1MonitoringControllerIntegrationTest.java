package com.simulathon.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simulathon.dto.AdminQuizUpdateRequest;
import com.simulathon.dto.AdminShortlistDecisionRequest;
import com.simulathon.entity.Admin;
import com.simulathon.entity.CompetitionPhase;
import com.simulathon.entity.Participant;
import com.simulathon.entity.ParticipantRole;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.PhaseStatus;
import com.simulathon.entity.Quiz;
import com.simulathon.entity.QuizAttempt;
import com.simulathon.entity.QuizAttemptStatus;
import com.simulathon.entity.QuizStatus;
import com.simulathon.entity.ShortlistDecisionType;
import com.simulathon.entity.Team;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import com.simulathon.entity.TeamPhaseStatus;
import com.simulathon.entity.TeamQuizResult;
import com.simulathon.repository.AdminRepository;
import com.simulathon.repository.CompetitionPhaseRepository;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.PhaseShortlistDecisionRepository;
import com.simulathon.repository.QuizAttemptRepository;
import com.simulathon.repository.QuizRepository;
import com.simulathon.repository.TeamPhaseStatusRepository;
import com.simulathon.repository.TeamQuizResultRepository;
import com.simulathon.repository.TeamRepository;
import com.simulathon.security.JwtService;
import com.simulathon.service.TeamScoringAndShortlistService;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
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
    "DB_URL=jdbc:h2:mem:admin_monitoring_integration;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "DB_USERNAME=sa",
    "DB_PASSWORD=",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false",
    "app.quiz.expiry-sweeper.enabled=false",
    "app.security.jwt.secret=simulathon-test-jwt-signing-key-minimum-64-bytes-long-for-security!"
})
class AdminRound1MonitoringControllerIntegrationTest {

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
    private QuizRepository quizRepository;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private ParticipantRepository participantRepository;

    @Autowired
    private QuizAttemptRepository attemptRepository;

    @Autowired
    private TeamQuizResultRepository teamQuizResultRepository;

    @Autowired
    private TeamPhaseStatusRepository teamPhaseStatusRepository;

    @Autowired
    private PhaseShortlistDecisionRepository shortlistDecisionRepository;

    @Autowired
    private TeamScoringAndShortlistService scoringAndShortlistService;

    private Admin admin;
    private String adminToken;
    private CompetitionPhase round1Phase;
    private CompetitionPhase round2Phase;
    private Quiz round1Quiz;
    private Team alphaTeam;
    private Team betaTeam;
    private Team gammaNoAttemptTeam;
    private Team excludedTeam;
    private String participantToken;

    @BeforeEach
    void setUp() {
        shortlistDecisionRepository.deleteAll();
        teamPhaseStatusRepository.deleteAll();
        teamQuizResultRepository.deleteAll();
        attemptRepository.deleteAll();
        quizRepository.deleteAll();
        phaseRepository.deleteAll();
        participantRepository.deleteAll();
        teamRepository.deleteAll();
        adminRepository.deleteAll();

        admin = new Admin();
        admin.setUsername("monitoring_admin");
        admin.setPasswordHash("$2a$12$dummyAdminHashForMonitoringIntegrationTest12345678");
        admin.setActive(true);
        admin = adminRepository.saveAndFlush(admin);
        adminToken = jwtService.generateAdminToken(admin);

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        round1Phase = createPhase(PhaseCode.ROUND_1, 1, "Round 1 Olympiad", PhaseStatus.OPEN, now);
        round2Phase = createPhase(PhaseCode.ROUND_2, 2, "Round 2 Design", PhaseStatus.SCHEDULED, now);

        round1Quiz = new Quiz();
        round1Quiz.setPhase(round1Phase);
        round1Quiz.setTitle("Round 1 Olympiad 2027");
        round1Quiz.setStatus(QuizStatus.OPEN);
        round1Quiz.setDurationMinutes(45);
        round1Quiz.setOpenAt(now.minusHours(2));
        round1Quiz.setCloseAt(now.plusHours(4));
        round1Quiz.setTotalMarks(new BigDecimal("100.00"));
        round1Quiz.setDefaultMarksPerQuestion(new BigDecimal("4.00"));
        round1Quiz.setQualifyingMark(new BigDecimal("75.00"));
        round1Quiz.setNegativeMarkingEnabled(false);
        round1Quiz.setDefaultNegativeMarks(BigDecimal.ZERO);
        round1Quiz.setMaxAttempts(2);
        round1Quiz.setCreatedByAdmin(admin);
        round1Quiz.setUpdatedByAdmin(admin);
        round1Quiz = quizRepository.saveAndFlush(round1Quiz);

        // Alpha: 4 members, member1 best=90 (70 then 90), member2=80, member3=70, member4=NOT_STARTED -> avg = 240/4 = 60.00
        alphaTeam = createTeam("TH27-SIM-0001", "Alpha Dynamics", 4);
        participantToken = jwtService.generateParticipantToken(alphaTeam.getParticipants().getFirst(), alphaTeam);
        createAttempt(round1Quiz, alphaTeam, alphaTeam.getParticipants().get(0), 1, QuizAttemptStatus.SUBMITTED, new BigDecimal("70.00"), now.minusMinutes(40));
        createAttempt(round1Quiz, alphaTeam, alphaTeam.getParticipants().get(0), 2, QuizAttemptStatus.SUBMITTED, new BigDecimal("90.00"), now.minusMinutes(25));
        createAttempt(round1Quiz, alphaTeam, alphaTeam.getParticipants().get(1), 1, QuizAttemptStatus.SUBMITTED, new BigDecimal("80.00"), now.minusMinutes(30));
        createAttempt(round1Quiz, alphaTeam, alphaTeam.getParticipants().get(2), 1, QuizAttemptStatus.AUTO_SUBMITTED, new BigDecimal("70.00"), now.minusMinutes(20));
        scoringAndShortlistService.recalculateTeamQuizResult(round1Quiz, alphaTeam);

        // Beta: 3 members, all score 80 -> avg = 80.00 (>= 75.00 qualifying mark, must NOT auto-shortlist!)
        betaTeam = createTeam("TH27-SIM-0002", "Beta Mechanics", 3);
        for (Participant p : betaTeam.getParticipants()) {
            createAttempt(round1Quiz, betaTeam, p, 1, QuizAttemptStatus.SUBMITTED, new BigDecimal("80.00"), now.minusMinutes(15));
        }
        scoringAndShortlistService.recalculateTeamQuizResult(round1Quiz, betaTeam);

        // Gamma: 3 members, 0 attempts -> appears on leaderboard with 0.00 and absent=3
        gammaNoAttemptTeam = createTeam("TH27-SIM-0003", "Gamma Zero", 3);

        // Excluded team: explicitly NOT_ELIGIBLE in ROUND_1 -> excluded from leaderboard/review/shortlist
        excludedTeam = createTeam("TH27-SIM-0004", "Excluded Team", 3);
        TeamPhaseStatus excludedStatus = new TeamPhaseStatus();
        excludedStatus.setTeam(excludedTeam);
        excludedStatus.setPhase(round1Phase);
        excludedStatus.setEligibilityStatus(TeamPhaseEligibilityStatus.NOT_ELIGIBLE);
        teamPhaseStatusRepository.saveAndFlush(excludedStatus);
    }

    @Test
    void enforcesAdminAuthorizationAndRejectsParticipantTokensOnAllNewEndpoints() throws Exception {
        mockMvc.perform(get("/api/v1/admin/quizzes/" + round1Quiz.getId() + "/leaderboard"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(
                get("/api/v1/admin/quizzes/" + round1Quiz.getId() + "/leaderboard")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + participantToken)
            )
            .andExpect(status().isForbidden());

        mockMvc.perform(
                get("/api/v1/admin/quizzes/" + round1Quiz.getId() + "/teams/" + alphaTeam.getId() + "/attempts")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + participantToken)
            )
            .andExpect(status().isForbidden());

        mockMvc.perform(
                post("/api/v1/admin/phases/ROUND_1/teams/" + alphaTeam.getId() + "/shortlist")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + participantToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new AdminShortlistDecisionRequest(ShortlistDecisionType.SHORTLISTED, "Try bypass", null)
                    ))
            )
            .andExpect(status().isForbidden());

        mockMvc.perform(
                get("/api/v1/admin/phases/ROUND_1/teams/" + alphaTeam.getId() + "/shortlist-history")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + participantToken)
            )
            .andExpect(status().isForbidden());
    }

    @Test
    void returnsRankedLeaderboardIncludingZeroAttemptTeamsAndNoAutoShortlisting() throws Exception {
        MvcResult result = mockMvc.perform(
                get("/api/v1/admin/quizzes/" + round1Quiz.getId() + "/leaderboard?page=0&size=10")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalTeams").value(3))
            .andExpect(jsonPath("$.entries", hasSize(3)))
            // Rank 1: Beta (avg 80.00 >= 75.00, NOT automatically shortlisted!)
            .andExpect(jsonPath("$.entries[0].rank").value(1))
            .andExpect(jsonPath("$.entries[0].teamRegistrationId").value("TH27-SIM-0002"))
            .andExpect(jsonPath("$.entries[0].teamAverageScore").value(80.0))
            .andExpect(jsonPath("$.entries[0].meetsQualifyingMark").value(true))
            .andExpect(jsonPath("$.entries[0].shortlistedForRound2").value(false))
            // Rank 2: Alpha (avg 60.00, 1 absent out of 4)
            .andExpect(jsonPath("$.entries[1].rank").value(2))
            .andExpect(jsonPath("$.entries[1].teamRegistrationId").value("TH27-SIM-0001"))
            .andExpect(jsonPath("$.entries[1].totalRegisteredMembers").value(4))
            .andExpect(jsonPath("$.entries[1].completedAttemptsCount").value(3))
            .andExpect(jsonPath("$.entries[1].absentMembersCount").value(1))
            .andExpect(jsonPath("$.entries[1].totalScoreSum").value(240.0))
            .andExpect(jsonPath("$.entries[1].teamAverageScore").value(60.0))
            .andExpect(jsonPath("$.entries[1].meetsQualifyingMark").value(false))
            // Rank 3: Gamma (0 attempts -> 0.00 score, 3 absent)
            .andExpect(jsonPath("$.entries[2].rank").value(3))
            .andExpect(jsonPath("$.entries[2].teamRegistrationId").value("TH27-SIM-0003"))
            .andExpect(jsonPath("$.entries[2].completedAttemptsCount").value(0))
            .andExpect(jsonPath("$.entries[2].absentMembersCount").value(3))
            .andExpect(jsonPath("$.entries[2].totalScoreSum").value(0.0))
            .andExpect(jsonPath("$.entries[2].teamAverageScore").value(0.0))
            .andReturn();

        String body = result.getResponse().getContentAsString().toLowerCase();
        assertThat(body)
            .doesNotContain("passwordhash")
            .doesNotContain("iscorrect")
            .doesNotContain("excluded");

        // Pagination bounds check
        mockMvc.perform(
                get("/api/v1/admin/quizzes/" + round1Quiz.getId() + "/leaderboard?page=0&size=2")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalTeams").value(3))
            .andExpect(jsonPath("$.totalPages").value(2))
            .andExpect(jsonPath("$.entries", hasSize(2)));

        mockMvc.perform(
                get("/api/v1/admin/quizzes/" + round1Quiz.getId() + "/leaderboard?page=0&size=500")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isBadRequest());
    }

    @Test
    void returnsTeamAttemptReviewWithHighestCompletedAttemptAndNotStartedMembersWithoutSecrets() throws Exception {
        MvcResult result = mockMvc.perform(
                get("/api/v1/admin/quizzes/" + round1Quiz.getId() + "/teams/" + alphaTeam.getId() + "/attempts")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.teamRegistrationId").value("TH27-SIM-0001"))
            .andExpect(jsonPath("$.totalRegisteredMembers").value(4))
            .andExpect(jsonPath("$.completedAttemptsCount").value(3))
            .andExpect(jsonPath("$.absentMembersCount").value(1))
            .andExpect(jsonPath("$.totalScoreSum").value(240.0))
            .andExpect(jsonPath("$.teamAverageScore").value(60.0))
            .andExpect(jsonPath("$.members", hasSize(4)))
            // Leader (Role=LEADER sorts first) has 2 attempts: #1=70 (unused), #2=90 (usedInTeamScore=true)
            .andExpect(jsonPath("$.members[0].role").value("LEADER"))
            .andExpect(jsonPath("$.members[0].attemptStatus").value("SUBMITTED"))
            .andExpect(jsonPath("$.members[0].countedAttemptNumber").value(2))
            .andExpect(jsonPath("$.members[0].individualScore").value(90.0))
            .andExpect(jsonPath("$.members[0].attempts", hasSize(2)))
            .andExpect(jsonPath("$.members[0].attempts[0].usedInTeamScore").value(false))
            .andExpect(jsonPath("$.members[0].attempts[0].securityEvents", hasSize(0)))
            .andExpect(jsonPath("$.members[0].attempts[1].usedInTeamScore").value(true))
            .andExpect(jsonPath("$.members[0].attempts[1].securityEvents", hasSize(0)))
            .andExpect(jsonPath("$.totalSecurityEvents").value(0))
            .andExpect(jsonPath("$.hasFlaggedAttempts").value(false))
            // 4th member has no attempts -> NOT_STARTED with 0.00
            .andExpect(jsonPath("$.members[3].attemptStatus").value("NOT_STARTED"))
            .andExpect(jsonPath("$.members[3].individualScore").value(0.0))
            .andExpect(jsonPath("$.members[3].attempts", hasSize(0)))
            .andReturn();

        // Team with zero attempts also returns non-null members & empty attempts arrays
        mockMvc.perform(
                get("/api/v1/admin/quizzes/" + round1Quiz.getId() + "/teams/" + gammaNoAttemptTeam.getId() + "/attempts")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.members", hasSize(3)))
            .andExpect(jsonPath("$.members[0].attemptStatus").value("NOT_STARTED"))
            .andExpect(jsonPath("$.members[0].attempts", hasSize(0)))
            .andExpect(jsonPath("$.totalSecurityEvents").value(0));

        String json = result.getResponse().getContentAsString().toLowerCase();
        assertThat(json)
            .doesNotContain("passwordhash")
            .doesNotContain("dummyhash")
            .doesNotContain("iscorrect");
    }

    @Test
    void handlesManualShortlistRejectDecisionUpdatesAndChronologicalAuditHistory() throws Exception {
        // 1. Shortlist Alpha even though Alpha's average (60) < qualifyingMark (75)
        mockMvc.perform(
                post("/api/v1/admin/phases/ROUND_1/teams/" + alphaTeam.getId() + "/shortlist")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new AdminShortlistDecisionRequest(
                        ShortlistDecisionType.SHORTLISTED,
                        "Strong core engineering scores despite 1 absent member",
                        round1Quiz.getId()
                    )))
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.decision").value("SHORTLISTED"))
            .andExpect(jsonPath("$.previousStatus").value("ELIGIBLE"))
            .andExpect(jsonPath("$.referenceScore").value(60.0))
            .andExpect(jsonPath("$.qualifyingThresholdSnapshot").value(75.0))
            .andExpect(jsonPath("$.sourcePhaseStatus.phaseCode").value("ROUND_1"))
            .andExpect(jsonPath("$.sourcePhaseStatus.eligibilityStatus").value("SHORTLISTED"))
            .andExpect(jsonPath("$.sourcePhaseStatus.shortlistedForNextRound").value(true))
            .andExpect(jsonPath("$.targetPhaseStatus.phaseCode").value("ROUND_2"))
            .andExpect(jsonPath("$.targetPhaseStatus.eligibilityStatus").value("ELIGIBLE"));

        // Team-level Round 2 eligibility granted to ALL Alpha participants
        for (Participant p : alphaTeam.getParticipants()) {
            assertThat(scoringAndShortlistService.isParticipantEligibleForPhase(p.getId(), PhaseCode.ROUND_2)).isTrue();
        }

        // 2. Reject Beta even though Beta met qualifyingMark (80 >= 75)
        mockMvc.perform(
                post("/api/v1/admin/phases/ROUND_1/teams/" + betaTeam.getId() + "/shortlist")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new AdminShortlistDecisionRequest(
                        ShortlistDecisionType.REJECTED,
                        "Disqualified on manual review",
                        round1Quiz.getId()
                    )))
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.sourcePhaseStatus.eligibilityStatus").value("REJECTED"))
            .andExpect(jsonPath("$.sourcePhaseStatus.shortlistedForNextRound").value(false))
            .andExpect(jsonPath("$.targetPhaseStatus.eligibilityStatus").value("NOT_ELIGIBLE"));

        // 3. Change Alpha's earlier decision from SHORTLISTED -> REJECTED and verify chronological audit trail
        mockMvc.perform(
                post("/api/v1/admin/phases/ROUND_1/teams/" + alphaTeam.getId() + "/shortlist")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new AdminShortlistDecisionRequest(
                        ShortlistDecisionType.REJECTED,
                        "Revised after review",
                        round1Quiz.getId()
                    )))
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.previousStatus").value("SHORTLISTED"))
            .andExpect(jsonPath("$.sourcePhaseStatus.eligibilityStatus").value("REJECTED"))
            .andExpect(jsonPath("$.targetPhaseStatus.eligibilityStatus").value("NOT_ELIGIBLE"));

        for (Participant p : alphaTeam.getParticipants()) {
            assertThat(scoringAndShortlistService.isParticipantEligibleForPhase(p.getId(), PhaseCode.ROUND_2)).isFalse();
        }

        mockMvc.perform(
                get("/api/v1/admin/phases/ROUND_1/teams/" + alphaTeam.getId() + "/shortlist-history")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(2)))
            .andExpect(jsonPath("$[0].decision").value("SHORTLISTED"))
            .andExpect(jsonPath("$[0].previousStatus").value("ELIGIBLE"))
            .andExpect(jsonPath("$[0].newStatus").value("SHORTLISTED"))
            .andExpect(jsonPath("$[0].decidedByAdminUsername").value("monitoring_admin"))
            .andExpect(jsonPath("$[1].decision").value("REJECTED"))
            .andExpect(jsonPath("$[1].previousStatus").value("SHORTLISTED"))
            .andExpect(jsonPath("$[1].newStatus").value("REJECTED"))
            .andExpect(jsonPath("$[1].remarks").value("Revised after review"));
    }

    @Test
    void recalculatesTeamQuizResultsWhenQualifyingMarkChangesWithoutMutatingAttemptScoresOrShortlists() throws Exception {
        // Shortlist Beta initially and leave Alpha un-shortlisted (Alpha avg=60.00 < 75.00)
        scoringAndShortlistService.applyManualShortlistDecision(
            betaTeam,
            round1Phase,
            round2Phase,
            false,
            admin,
            new BigDecimal("80.00"),
            new BigDecimal("75.00"),
            "Rejected before threshold change"
        );

        // Admin lowers qualifyingMark from 75.00 -> 55.00
        AdminQuizUpdateRequest lowerThresholdRequest = new AdminQuizUpdateRequest(
            round1Quiz.getTitle(),
            round1Quiz.getDescription(),
            round1Quiz.getInstructions(),
            round1Quiz.getStatus(),
            round1Quiz.getDurationMinutes(),
            round1Quiz.getOpenAt(),
            round1Quiz.getCloseAt(),
            round1Quiz.getTotalMarks(),
            round1Quiz.getDefaultMarksPerQuestion(),
            new BigDecimal("55.00"),
            round1Quiz.isNegativeMarkingEnabled(),
            round1Quiz.getDefaultNegativeMarks(),
            round1Quiz.getMaxAttempts(),
            round1Quiz.isRandomizeQuestions(),
            round1Quiz.isRandomizeOptions(),
            round1Quiz.isZeroForUnanswered(),
            round1Quiz.isResultsVisibleImmediately(),
            true
        );

        mockMvc.perform(
                put("/api/v1/admin/quizzes/" + round1Quiz.getId())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(lowerThresholdRequest))
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.qualifyingMark").value(55.0));

        // Alpha's TeamQuizResult snapshot & meetsQualifyingMark updated (60.00 >= 55.00), NOT auto-shortlisted!
        TeamQuizResult alphaUpdated = teamQuizResultRepository
            .findByQuizIdAndTeamId(round1Quiz.getId(), alphaTeam.getId())
            .orElseThrow();
        assertThat(alphaUpdated.getQualifyingMarkSnapshot()).isEqualByComparingTo("55.00");
        assertThat(alphaUpdated.isMeetsQualifyingMark()).isTrue();
        assertThat(alphaUpdated.getTeamAverageScore()).isEqualByComparingTo("60.00");
        assertThat(teamPhaseStatusRepository.findByTeamIdAndPhaseId(alphaTeam.getId(), round2Phase.getId())).isEmpty();

        // Beta's manual REJECTED shortlist decision remains unchanged
        TeamPhaseStatus betaRound1 = teamPhaseStatusRepository
            .findByTeamIdAndPhaseId(betaTeam.getId(), round1Phase.getId())
            .orElseThrow();
        assertThat(betaRound1.getEligibilityStatus()).isEqualTo(TeamPhaseEligibilityStatus.REJECTED);

        // Historical attempt scores remain untouched
        assertThat(attemptRepository.findByQuizIdAndTeamIdOrderByStartedAtAsc(round1Quiz.getId(), alphaTeam.getId()))
            .extracting(QuizAttempt::getScore)
            .containsExactlyInAnyOrder(
                new BigDecimal("70.00"),
                new BigDecimal("90.00"),
                new BigDecimal("80.00"),
                new BigDecimal("70.00")
            );
    }

    @Test
    void rejectsInvalidQuizTeamPhaseAndDecisionCombinations() throws Exception {
        // Excluded team rejected on team attempt review & manual shortlist
        mockMvc.perform(
                get("/api/v1/admin/quizzes/" + round1Quiz.getId() + "/teams/" + excludedTeam.getId() + "/attempts")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(containsString("NOT_ELIGIBLE")));

        mockMvc.perform(
                post("/api/v1/admin/phases/ROUND_1/teams/" + excludedTeam.getId() + "/shortlist")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new AdminShortlistDecisionRequest(ShortlistDecisionType.SHORTLISTED, "Should fail", null)
                    ))
            )
            .andExpect(status().isBadRequest());

        // Unsupported source phase (ROUND_2 / ROUND_3)
        mockMvc.perform(
                post("/api/v1/admin/phases/ROUND_2/teams/" + alphaTeam.getId() + "/shortlist")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new AdminShortlistDecisionRequest(ShortlistDecisionType.SHORTLISTED, "Invalid phase", null)
                    ))
            )
            .andExpect(status().isBadRequest());

        mockMvc.perform(
                get("/api/v1/admin/phases/ROUND_3/teams/" + alphaTeam.getId() + "/shortlist-history")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isBadRequest());

        // Disallowed ShortlistDecisionType (ELIGIBILITY_GRANTED)
        mockMvc.perform(
                post("/api/v1/admin/phases/ROUND_1/teams/" + alphaTeam.getId() + "/shortlist")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new AdminShortlistDecisionRequest(ShortlistDecisionType.ELIGIBILITY_GRANTED, "Invalid type", null)
                    ))
            )
            .andExpect(status().isBadRequest());

        // Unknown quizId & teamId -> 404
        mockMvc.perform(
                get("/api/v1/admin/quizzes/" + UUID.randomUUID() + "/leaderboard")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isNotFound());

        mockMvc.perform(
                get("/api/v1/admin/quizzes/" + round1Quiz.getId() + "/teams/" + UUID.randomUUID() + "/attempts")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isNotFound());
    }

    @Test
    void supportsFilteredLeaderboardAndPhaseWideShortlistHistory() throws Exception {
        // Mark beta shortlisted and alpha rejected so decision filters & global history have data
        mockMvc.perform(
                post("/api/v1/admin/phases/ROUND_1/teams/" + betaTeam.getId() + "/shortlist")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new AdminShortlistDecisionRequest(ShortlistDecisionType.SHORTLISTED, "Qualified", round1Quiz.getId())
                    ))
            )
            .andExpect(status().isOk());

        mockMvc.perform(
                post("/api/v1/admin/phases/ROUND_1/teams/" + alphaTeam.getId() + "/shortlist")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new AdminShortlistDecisionRequest(ShortlistDecisionType.REJECTED, "Needs improvement", round1Quiz.getId())
                    ))
            )
            .andExpect(status().isOk());

        // Filter by shortlistDecision = SHORTLISTED
        mockMvc.perform(
                get("/api/v1/admin/quizzes/" + round1Quiz.getId() + "/leaderboard")
                    .param("shortlistDecision", "SHORTLISTED")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalTeams").value(1))
            .andExpect(jsonPath("$.entries[0].teamName").value("Beta Mechanics"))
            .andExpect(jsonPath("$.qualifiedTeamsCount").value(1))
            .andExpect(jsonPath("$.shortlistedTeamsCount").value(1))
            .andExpect(jsonPath("$.rejectedTeamsCount").value(1))
            .andExpect(jsonPath("$.pendingReviewTeamsCount").value(1));

        // Filter by search + qualificationStatus
        mockMvc.perform(
                get("/api/v1/admin/quizzes/" + round1Quiz.getId() + "/leaderboard")
                    .param("search", "Gamma")
                    .param("qualificationStatus", "BELOW_QUALIFYING")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalTeams").value(1))
            .andExpect(jsonPath("$.entries[0].teamRegistrationId").value("TH27-SIM-0003"));

        // Global ROUND_1 shortlist history returns chronological reverse entries across all teams
        mockMvc.perform(
                get("/api/v1/admin/phases/ROUND_1/shortlist-history")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(2)))
            .andExpect(jsonPath("$[0].decidedByAdminUsername").value("monitoring_admin"));
    }

    private CompetitionPhase createPhase(
        PhaseCode code,
        int order,
        String title,
        PhaseStatus status,
        OffsetDateTime now
    ) {
        CompetitionPhase phase = new CompetitionPhase();
        phase.setPhaseCode(code);
        phase.setDisplayOrder(order);
        phase.setTitle(title);
        phase.setTimezone("Asia/Kolkata");
        phase.setStatus(status);
        phase.setEnabled(true);
        phase.setStartAt(now.minusHours(2));
        phase.setEndAt(now.plusHours(6));
        phase.setCreatedByAdmin(admin);
        phase.setUpdatedByAdmin(admin);
        return phaseRepository.saveAndFlush(phase);
    }

    private Team createTeam(String regId, String name, int size) {
        Team team = new Team();
        team.setTeamRegistrationId(regId);
        team.setTeamName(name);
        team.setCollegeName("PSG College of Technology");
        team = teamRepository.saveAndFlush(team);

        for (int i = 0; i < size; i++) {
            Participant p = new Participant();
            p.setTeam(team);
            p.setFullName(name + " User " + (i + 1));
            p.setEmail(regId.toLowerCase() + "_m" + i + "@psgtech.ac.in");
            p.setPhone("987651110" + i);
            p.setDepartment("Mechanical");
            p.setPasswordHash("$2a$12$dummyHashForParticipantAccount1234567890123");
            p.setRole(i == 0 ? ParticipantRole.LEADER : ParticipantRole.MEMBER);
            p = participantRepository.saveAndFlush(p);
            team.addParticipant(p);
        }
        return team;
    }

    private QuizAttempt createAttempt(
        Quiz quiz,
        Team team,
        Participant participant,
        int attemptNumber,
        QuizAttemptStatus status,
        BigDecimal score,
        OffsetDateTime startedAt
    ) {
        QuizAttempt attempt = new QuizAttempt();
        attempt.setQuiz(quiz);
        attempt.setTeam(team);
        attempt.setParticipant(participant);
        attempt.setAttemptNumber(attemptNumber);
        attempt.setStatus(status);
        attempt.setStartedAt(startedAt);
        attempt.setDurationMinutesSnapshot(45);
        attempt.setDeadlineAt(startedAt.plusMinutes(45));
        attempt.setSubmittedAt(startedAt.plusMinutes(20));
        attempt.setAutoSubmitted(status == QuizAttemptStatus.AUTO_SUBMITTED);
        attempt.setTotalQuestions(25);
        attempt.setAnsweredCount(25);
        attempt.setScore(score);
        attempt.setMaxPossibleScore(new BigDecimal("100.00"));
        return attemptRepository.saveAndFlush(attempt);
    }
}
