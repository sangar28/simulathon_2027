package com.simulathon.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simulathon.dto.AdminShortlistDecisionRequest;
import com.simulathon.entity.Admin;
import com.simulathon.entity.CompetitionPhase;
import com.simulathon.entity.Participant;
import com.simulathon.entity.ParticipantRole;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.PhaseStatus;
import com.simulathon.entity.ShortlistDecisionType;
import com.simulathon.entity.Team;
import com.simulathon.repository.AdminRepository;
import com.simulathon.repository.CompetitionPhaseRepository;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.PhaseShortlistDecisionRepository;
import com.simulathon.repository.TeamPhaseStatusRepository;
import com.simulathon.repository.TeamRepository;
import com.simulathon.security.JwtService;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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
    "DB_URL=jdbc:h2:mem:participant_phase_integration;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "DB_USERNAME=sa",
    "DB_PASSWORD=",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false",
    "app.quiz.expiry-sweeper.enabled=false",
    "app.security.jwt.secret=simulathon-test-jwt-signing-key-minimum-64-bytes-long-for-security!"
})
class ParticipantPhaseControllerIntegrationTest {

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
    private TeamPhaseStatusRepository teamPhaseStatusRepository;

    @Autowired
    private PhaseShortlistDecisionRepository shortlistDecisionRepository;

    private Admin admin;
    private String adminToken;
    private Team shortlistedTeam;
    private Team rejectedTeam;
    private Team pendingTeam;
    private String shortlistedToken;
    private String rejectedToken;
    private String pendingToken;

    @BeforeEach
    void setUp() {
        shortlistDecisionRepository.deleteAll();
        teamPhaseStatusRepository.deleteAll();
        phaseRepository.deleteAll();
        participantRepository.deleteAll();
        teamRepository.deleteAll();
        adminRepository.deleteAll();

        admin = new Admin();
        admin.setUsername("phase_admin");
        admin.setPasswordHash("$2a$12$dummyAdminHashForPhaseIntegrationTest12345678901");
        admin.setActive(true);
        admin = adminRepository.saveAndFlush(admin);
        adminToken = jwtService.generateAdminToken(admin);

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        CompetitionPhase round1 = new CompetitionPhase();
        round1.setPhaseCode(PhaseCode.ROUND_1);
        round1.setDisplayOrder(1);
        round1.setTitle("Engineering Olympiad");
        round1.setStatus(PhaseStatus.OPEN);
        round1.setEnabled(true);
        round1.setStartAt(now.minusHours(2));
        round1.setEndAt(now.plusHours(4));
        round1.setCreatedByAdmin(admin);
        phaseRepository.saveAndFlush(round1);

        CompetitionPhase round2 = new CompetitionPhase();
        round2.setPhaseCode(PhaseCode.ROUND_2);
        round2.setDisplayOrder(2);
        round2.setTitle("Engineering Ideation & Design");
        round2.setStatus(PhaseStatus.OPEN);
        round2.setEnabled(true);
        round2.setInstructions("Upload your CAD & working principle brief.");
        round2.setProblemStatementTitle("Modular Solar Water Purifier");
        round2.setProblemStatementContent("Confidential Round 2 Design Brief for Shortlisted Teams Only.");
        round2.setSubmissionOpenAt(now);
        round2.setSubmissionDeadlineAt(now.plusDays(3));
        round2.setCreatedByAdmin(admin);
        phaseRepository.saveAndFlush(round2);

        CompetitionPhase round3 = new CompetitionPhase();
        round3.setPhaseCode(PhaseCode.ROUND_3);
        round3.setDisplayOrder(3);
        round3.setTitle("Simulation & Hardware Challenge");
        round3.setStatus(PhaseStatus.SCHEDULED);
        round3.setEnabled(true);
        round3.setVenue("Sri Eshwar College of Engineering, Coimbatore");
        round3.setCreatedByAdmin(admin);
        phaseRepository.saveAndFlush(round3);

        shortlistedTeam = createTeam("TH27-SIM-0201", "Rotor Craft");
        rejectedTeam = createTeam("TH27-SIM-0202", "Torque Force");
        pendingTeam = createTeam("TH27-SIM-0203", "Fluid Motion");

        shortlistedToken = jwtService.generateParticipantToken(shortlistedTeam.getParticipants().getFirst(), shortlistedTeam);
        rejectedToken = jwtService.generateParticipantToken(rejectedTeam.getParticipants().getFirst(), rejectedTeam);
        pendingToken = jwtService.generateParticipantToken(pendingTeam.getParticipants().getFirst(), pendingTeam);
    }

    @Test
    void enforcesAuthenticationAndParticipantIsolationOnPhaseEndpoints() throws Exception {
        mockMvc.perform(get("/api/v1/participant/phases"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(
                get("/api/v1/participant/phases")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/participant/phases/ROUND_2/access"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/participant/phases/shortlist-status"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(
                get("/api/v1/participant/phases/shortlist-status")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isForbidden());
    }

    @Test
    void enforcesManualShortlistDecisionAndBackendRound2EligibilityGate() throws Exception {
        // Admin manually shortlists shortlistedTeam and rejects rejectedTeam; pendingTeam untouched
        mockMvc.perform(
                post("/api/v1/admin/phases/ROUND_1/teams/" + shortlistedTeam.getId() + "/shortlist")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new AdminShortlistDecisionRequest(ShortlistDecisionType.SHORTLISTED, "Strong engineering base", null)
                    ))
            )
            .andExpect(status().isOk());

        mockMvc.perform(
                post("/api/v1/admin/phases/ROUND_1/teams/" + rejectedTeam.getId() + "/shortlist")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new AdminShortlistDecisionRequest(ShortlistDecisionType.REJECTED, "Below cutoff", null)
                    ))
            )
            .andExpect(status().isOk());

        // Shortlisted team sees SHORTLISTED + round2Unlocked=true on own phases list
        MvcResult shortlistedRes = mockMvc.perform(
                get("/api/v1/participant/phases")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + shortlistedToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(3)))
            .andExpect(jsonPath("$[0].phaseCode").value("ROUND_1"))
            .andExpect(jsonPath("$[0].shortlistDecision").value("SHORTLISTED"))
            .andExpect(jsonPath("$[1].phaseCode").value("ROUND_2"))
            .andExpect(jsonPath("$[1].round2Unlocked").value(true))
            .andExpect(jsonPath("$[1].teamEligibilityStatus").value("ELIGIBLE"))
            .andReturn();

        // Must never expose other teams' IDs/names or confidential Round 2 remarks
        String shortlistedJson = shortlistedRes.getResponse().getContentAsString();
        assertThat(shortlistedJson)
            .doesNotContain("Torque Force")
            .doesNotContain("Fluid Motion")
            .doesNotContain("Strong engineering base");

        // Shortlisted team can enter Round 2 endpoint and read problem statement
        mockMvc.perform(
                get("/api/v1/participant/phases/ROUND_2/access")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + shortlistedToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.phaseCode").value("ROUND_2"))
            .andExpect(jsonPath("$.problemStatementTitle").value("Modular Solar Water Purifier"))
            .andExpect(jsonPath("$.problemStatementContent")
                .value("Confidential Round 2 Design Brief for Shortlisted Teams Only."));

        // Rejected team sees NOT_SHORTLISTED + round2Unlocked=false and is blocked with 403 at Round 2 endpoint
        MvcResult rejectedRes = mockMvc.perform(
                get("/api/v1/participant/phases")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + rejectedToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].shortlistDecision").value("NOT_SHORTLISTED"))
            .andExpect(jsonPath("$[1].round2Unlocked").value(false))
            .andExpect(jsonPath("$[1].instructions").value(nullValue()))
            .andReturn();
        assertThat(rejectedRes.getResponse().getContentAsString())
            .doesNotContain("Confidential Round 2 Design Brief");

        mockMvc.perform(
                get("/api/v1/participant/phases/ROUND_2/access")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + rejectedToken)
            )
            .andExpect(status().isForbidden());

        // Pending review team sees PENDING_REVIEW + round2Unlocked=false and is blocked with 403 at Round 2 endpoint
        mockMvc.perform(
                get("/api/v1/participant/phases")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + pendingToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].shortlistDecision").value("PENDING_REVIEW"))
            .andExpect(jsonPath("$[1].round2Unlocked").value(false));

        mockMvc.perform(
                get("/api/v1/participant/phases/ROUND_2/access")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + pendingToken)
            )
            .andExpect(status().isForbidden());
    }

    @Test
    void shortlistStatusReflectsAuthoritativeDecisionEvenWhenPhasesAreDraftOrDisabled() throws Exception {
        // Put ROUND_2 in DRAFT (enabled=false) and disable ROUND_1 (mirrors post-Round-1 staging transition)
        CompetitionPhase round1 = phaseRepository.findByPhaseCode(PhaseCode.ROUND_1).orElseThrow();
        round1.setEnabled(false);
        round1.setStatus(PhaseStatus.CLOSED);
        phaseRepository.saveAndFlush(round1);

        CompetitionPhase round2 = phaseRepository.findByPhaseCode(PhaseCode.ROUND_2).orElseThrow();
        round2.setEnabled(false);
        round2.setStatus(PhaseStatus.DRAFT);
        phaseRepository.saveAndFlush(round2);

        // Admin shortlists shortlistedTeam and rejects rejectedTeam; pendingTeam untouched
        mockMvc.perform(
                post("/api/v1/admin/phases/ROUND_1/teams/" + shortlistedTeam.getId() + "/shortlist")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new AdminShortlistDecisionRequest(ShortlistDecisionType.SHORTLISTED, "Top design approach", null)
                    ))
            )
            .andExpect(status().isOk());

        mockMvc.perform(
                post("/api/v1/admin/phases/ROUND_1/teams/" + rejectedTeam.getId() + "/shortlist")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new AdminShortlistDecisionRequest(ShortlistDecisionType.REJECTED, "Needs refinement", null)
                    ))
            )
            .andExpect(status().isOk());

        // Hidden DRAFT/disabled phases are still omitted from /phases (no confidential brief leak)
        mockMvc.perform(
                get("/api/v1/participant/phases")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + shortlistedToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].phaseCode").value("ROUND_3"));

        // Yet /phases/shortlist-status returns exact persisted decisions across repeated fetches (refresh-safe)
        for (int attempt = 0; attempt < 2; attempt++) {
            MvcResult res = mockMvc.perform(
                    get("/api/v1/participant/phases/shortlist-status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + shortlistedToken)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teamRegistrationId").value("TH27-SIM-0201"))
                .andExpect(jsonPath("$.isTeamLeader").value(true))
                .andExpect(jsonPath("$.shortlistDecision").value("SHORTLISTED"))
                .andExpect(jsonPath("$.round1EligibilityStatus").value("SHORTLISTED"))
                .andExpect(jsonPath("$.round2EligibilityStatus").value("ELIGIBLE"))
                .andExpect(jsonPath("$.round2Eligible").value(true))
                .andExpect(jsonPath("$.round2PhasePublished").value(false))
                .andExpect(jsonPath("$.round2Unlocked").value(false))
                .andReturn();
            assertThat(res.getResponse().getContentAsString())
                .doesNotContain("Top design approach")
                .doesNotContain("Torque Force")
                .doesNotContain("Confidential Round 2 Design Brief");
        }

        // Non-leader member of shortlisted team sees SHORTLISTED with isTeamLeader=false
        Participant nonLeaderMember = shortlistedTeam.getParticipants().get(1);
        String memberToken = jwtService.generateParticipantToken(nonLeaderMember, shortlistedTeam);
        mockMvc.perform(
                get("/api/v1/participant/phases/shortlist-status")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.isTeamLeader").value(false))
            .andExpect(jsonPath("$.shortlistDecision").value("SHORTLISTED"))
            .andExpect(jsonPath("$.round2Eligible").value(true));

        // Rejected team sees NOT_SHORTLISTED; pending team sees PENDING_REVIEW
        mockMvc.perform(
                get("/api/v1/participant/phases/shortlist-status")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + rejectedToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.shortlistDecision").value("NOT_SHORTLISTED"))
            .andExpect(jsonPath("$.round2Eligible").value(false))
            .andExpect(jsonPath("$.round2Unlocked").value(false));

        mockMvc.perform(
                get("/api/v1/participant/phases/shortlist-status")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + pendingToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.shortlistDecision").value("PENDING_REVIEW"))
            .andExpect(jsonPath("$.round2Eligible").value(false))
            .andExpect(jsonPath("$.round2Unlocked").value(false));

        // Once admin publishes ROUND_2, round2Unlocked flips true while preserving SHORTLISTED
        round2.setEnabled(true);
        round2.setStatus(PhaseStatus.OPEN);
        phaseRepository.saveAndFlush(round2);

        mockMvc.perform(
                get("/api/v1/participant/phases/shortlist-status")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + shortlistedToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.shortlistDecision").value("SHORTLISTED"))
            .andExpect(jsonPath("$.round2PhasePublished").value(true))
            .andExpect(jsonPath("$.round2Unlocked").value(true));
    }

    @Test
    void round3RejectionDoesNotOverwriteRound1ShortlistDecisionOrRevokeRound2ReadAccess() throws Exception {
        mockMvc.perform(
                post("/api/v1/admin/phases/ROUND_1/teams/" + shortlistedTeam.getId() + "/shortlist")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new AdminShortlistDecisionRequest(ShortlistDecisionType.SHORTLISTED, "Advance R2", null)
                    ))
            )
            .andExpect(status().isOk());

        // Later reject team for Round 3
        mockMvc.perform(
                post("/api/v1/admin/round-2/submissions/teams/" + shortlistedTeam.getId() + "/shortlist")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(
                        new AdminShortlistDecisionRequest(ShortlistDecisionType.REJECTED, "Not selected for R3", null)
                    ))
            )
            .andExpect(status().isOk());

        // Team remains shortlisted from Round 1 with Round 2 read access preserved
        mockMvc.perform(
                get("/api/v1/participant/phases/shortlist-status")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + shortlistedToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.shortlistDecision").value("SHORTLISTED"))
            .andExpect(jsonPath("$.round1EligibilityStatus").value("SHORTLISTED"))
            .andExpect(jsonPath("$.round2EligibilityStatus").value("REJECTED"))
            .andExpect(jsonPath("$.round3EligibilityStatus").value("NOT_ELIGIBLE"))
            .andExpect(jsonPath("$.round2Eligible").value(true))
            .andExpect(jsonPath("$.round2Unlocked").value(true));

        mockMvc.perform(
                get("/api/v1/participant/phases")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + shortlistedToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].shortlistDecision").value("SHORTLISTED"))
            .andExpect(jsonPath("$[1].shortlistDecision").value("SHORTLISTED"))
            .andExpect(jsonPath("$[1].round2Unlocked").value(true));
    }

    private Team createTeam(String regId, String name) {
        Team team = new Team();
        team.setTeamRegistrationId(regId);
        team.setTeamName(name);
        team.setCollegeName("PSG College of Technology");
        team = teamRepository.saveAndFlush(team);

        for (int i = 0; i < 3; i++) {
            Participant p = new Participant();
            p.setTeam(team);
            p.setFullName(name + " Member " + (i + 1));
            p.setEmail(regId.toLowerCase() + "_m" + i + "@psgtech.ac.in");
            p.setPhone("987653330" + i);
            p.setDepartment("Mechanical");
            p.setPasswordHash("$2a$12$dummyHashForPhaseParticipant123456789012345");
            p.setRole(i == 0 ? ParticipantRole.LEADER : ParticipantRole.MEMBER);
            p = participantRepository.saveAndFlush(p);
            team.addParticipant(p);
        }
        return team;
    }
}
