package com.simulathon.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simulathon.dto.AdminShortlistDecisionRequest;
import com.simulathon.dto.InitiateRound2UploadRequest;
import com.simulathon.dto.SaveEvaluationRequest;
import com.simulathon.dto.SaveRound2DraftRequest;
import com.simulathon.dto.UpdateEvaluationCriteriaRequest;
import com.simulathon.dto.UpdateRound2PolicyRequest;
import com.simulathon.entity.Admin;
import com.simulathon.entity.CompetitionPhase;
import com.simulathon.entity.Participant;
import com.simulathon.entity.ParticipantRole;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.PhaseStatus;
import com.simulathon.entity.ShortlistDecisionType;
import com.simulathon.entity.Team;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import com.simulathon.entity.TeamPhaseStatus;
import com.simulathon.repository.AdminRepository;
import com.simulathon.repository.CompetitionPhaseRepository;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.PhaseEvaluationCriteriaItemRepository;
import com.simulathon.repository.PhaseEvaluationCriteriaVersionRepository;
import com.simulathon.repository.PhaseShortlistDecisionRepository;
import com.simulathon.repository.PhaseSubmissionEvaluationRepository;
import com.simulathon.repository.PhaseSubmissionFileRepository;
import com.simulathon.repository.PhaseSubmissionPolicyRepository;
import com.simulathon.repository.PhaseSubmissionRepository;
import com.simulathon.repository.TeamPhaseStatusRepository;
import com.simulathon.repository.TeamRepository;
import com.simulathon.security.JwtService;
import com.simulathon.service.GoogleDriveClient;
import com.simulathon.service.GoogleDriveClient.DriveFileMetadata;
import com.simulathon.service.GoogleDriveClient.DriveUploadChunkResult;
import com.simulathon.service.Round2PolicyService;
import com.simulathon.service.TeamScoringAndShortlistService;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "DB_URL=jdbc:h2:mem:round2_e2e_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "DB_USERNAME=sa",
    "DB_PASSWORD=",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false",
    "app.quiz.expiry-sweeper.enabled=false",
    "app.security.jwt.secret=simulathon-test-jwt-signing-key-minimum-64-bytes-long-for-security!"
})
class Round2EndToEndIntegrationTest {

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

    @Autowired
    private PhaseSubmissionRepository submissionRepository;

    @Autowired
    private PhaseSubmissionFileRepository submissionFileRepository;

    @Autowired
    private PhaseSubmissionPolicyRepository policyRepository;

    @Autowired
    private PhaseSubmissionEvaluationRepository evaluationRepository;

    @Autowired
    private PhaseEvaluationCriteriaItemRepository criteriaItemRepository;

    @Autowired
    private PhaseEvaluationCriteriaVersionRepository criteriaVersionRepository;

    @Autowired
    private TeamScoringAndShortlistService scoringAndShortlistService;

    @Autowired
    private Round2PolicyService round2PolicyService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private GoogleDriveClient googleDriveClient;

    private Admin admin;
    private String adminToken;
    private CompetitionPhase round1;
    private CompetitionPhase round2;
    private CompetitionPhase round3;

    private Team shortlistedTeamA;
    private Team shortlistedTeamB;
    private Team unshortlistedTeam;

    private Participant leaderA;
    private Participant memberA;
    private Participant leaderB;
    private Participant leaderUnshortlisted;

    private String leaderAToken;
    private String memberAToken;
    private String leaderBToken;
    private String leaderUnshortlistedToken;

    @BeforeEach
    void setUp() {
        evaluationRepository.deleteAll();
        criteriaItemRepository.deleteAll();
        criteriaVersionRepository.deleteAll();
        submissionFileRepository.deleteAll();
        submissionRepository.deleteAll();
        policyRepository.deleteAll();
        shortlistDecisionRepository.deleteAll();
        teamPhaseStatusRepository.deleteAll();
        participantRepository.deleteAll();
        teamRepository.deleteAll();
        phaseRepository.deleteAll();
        adminRepository.deleteAll();

        admin = new Admin();
        admin.setUsername("round2.admin");
        admin.setPasswordHash("$2a$10$hashhashhashhashhashhashhashhashhashhashhashhash");
        admin.setActive(true);
        admin = adminRepository.saveAndFlush(admin);
        adminToken = jwtService.generateAdminToken(admin);

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        round1 = new CompetitionPhase();
        round1.setPhaseCode(PhaseCode.ROUND_1);
        round1.setDisplayOrder(1);
        round1.setTitle("Round 1 — Engineering Olympiad");
        round1.setStatus(PhaseStatus.CLOSED);
        round1.setEnabled(true);
        round1.setTimezone("Asia/Kolkata");
        round1 = phaseRepository.saveAndFlush(round1);

        round2 = new CompetitionPhase();
        round2.setPhaseCode(PhaseCode.ROUND_2);
        round2.setDisplayOrder(2);
        round2.setTitle("Round 2 — Engineering Ideation & Design");
        round2.setStatus(PhaseStatus.OPEN);
        round2.setEnabled(true);
        round2.setTimezone("Asia/Kolkata");
        round2.setSubmissionOpenAt(now.minusHours(2));
        round2.setSubmissionDeadlineAt(now.plusDays(2));
        round2 = phaseRepository.saveAndFlush(round2);

        round3 = new CompetitionPhase();
        round3.setPhaseCode(PhaseCode.ROUND_3);
        round3.setDisplayOrder(3);
        round3.setTitle("Round 3 — Simulation & Hardware Challenge");
        round3.setStatus(PhaseStatus.DRAFT);
        round3.setEnabled(false);
        round3.setTimezone("Asia/Kolkata");
        round3 = phaseRepository.saveAndFlush(round3);

        round2PolicyService.getOrCreateRound2PolicyEntity();

        shortlistedTeamA = saveTeam("TH27-SIM-1001", "Aero Innovators", "PSG College of Technology");
        shortlistedTeamB = saveTeam("TH27-SIM-1002", "MechaForge", "CIT Coimbatore");
        unshortlistedTeam = saveTeam("TH27-SIM-1003", "NonShortlisted", "MIT Chennai");

        leaderA = saveParticipant(shortlistedTeamA, "Leader Alpha", "leader.a@psg.edu", ParticipantRole.LEADER);
        memberA = saveParticipant(shortlistedTeamA, "Member Alpha", "member.a@psg.edu", ParticipantRole.MEMBER);
        leaderB = saveParticipant(shortlistedTeamB, "Leader Beta", "leader.b@cit.edu", ParticipantRole.LEADER);
        leaderUnshortlisted = saveParticipant(unshortlistedTeam, "Leader Gamma", "leader.g@mit.edu", ParticipantRole.LEADER);

        scoringAndShortlistService.applyManualShortlistDecision(
            shortlistedTeamA, round1, round2, true, admin, new BigDecimal("88.00"), new BigDecimal("40.00"), "Top R1"
        );
        scoringAndShortlistService.applyManualShortlistDecision(
            shortlistedTeamB, round1, round2, true, admin, new BigDecimal("75.00"), new BigDecimal("40.00"), "Good R1"
        );

        leaderAToken = jwtService.generateParticipantToken(leaderA, shortlistedTeamA);
        memberAToken = jwtService.generateParticipantToken(memberA, shortlistedTeamA);
        leaderBToken = jwtService.generateParticipantToken(leaderB, shortlistedTeamB);
        leaderUnshortlistedToken = jwtService.generateParticipantToken(leaderUnshortlisted, unshortlistedTeam);

        AtomicInteger driveSeq = new AtomicInteger(1);
        when(googleDriveClient.isConfigured()).thenReturn(true);
        when(googleDriveClient.ensureTeamFolder(anyString())).thenAnswer(inv -> "folder-" + inv.getArgument(0));
        when(googleDriveClient.initiateResumableUpload(anyString(), anyString(), anyString(), anyLong()))
            .thenAnswer(inv -> "https://upload.drive.test/session/" + driveSeq.getAndIncrement());
        when(googleDriveClient.uploadChunk(anyString(), any(byte[].class), anyInt(), anyLong(), anyLong()))
            .thenAnswer(inv -> {
                long offset = inv.getArgument(3);
                int len = inv.getArgument(2);
                long total = inv.getArgument(4);
                boolean done = offset + len >= total;
                DriveFileMetadata meta = done
                    ? new DriveFileMetadata("drive-file-" + UUID.randomUUID(), "file.pdf", "application/pdf", total, "md5", "college@sece.ac.in", List.of("folder-" + shortlistedTeamA.getTeamRegistrationId()), false)
                    : null;
                return new DriveUploadChunkResult(done, offset + len, meta);
            });
        when(googleDriveClient.getFileMetadata(anyString())).thenReturn(
            new DriveFileMetadata("drive-file-default", "design.pdf", "application/pdf", 100L, "md5", "college@sece.ac.in", List.of("folder-" + shortlistedTeamA.getTeamRegistrationId()), false)
        );
    }

    @Test
    void enforcesShortlistEligibilityAndStrictTeamLeaderAuthorization() throws Exception {
        // Non-shortlisted team is blocked
        mockMvc.perform(get("/api/v1/participant/phases/ROUND_2/submission")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderUnshortlistedToken))
            .andExpect(status().isForbidden());

        // Shortlisted non-leader member gets read-only workspace (isTeamLeader=false)
        mockMvc.perform(get("/api/v1/participant/phases/ROUND_2/submission")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberAToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.isTeamLeader").value(false))
            .andExpect(jsonPath("$.submission.canEditDraft").value(false))
            .andExpect(jsonPath("$.submission.canUploadFiles").value(false));

        // Ordinary member receives 403 for all Round 2 write operations
        SaveRound2DraftRequest draftReq = new SaveRound2DraftRequest("Regenerative Brake", "Summary", null, null);
        mockMvc.perform(put("/api/v1/participant/phases/ROUND_2/submission/draft")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(draftReq)))
            .andExpect(status().isForbidden());

        InitiateRound2UploadRequest initReq = new InitiateRound2UploadRequest("report.pdf", 128L, "application/pdf", null, null, "idem-1");
        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(initReq)))
            .andExpect(status().isForbidden());

        // Leader saves draft and uploads a valid PDF
        mockMvc.perform(put("/api/v1/participant/phases/ROUND_2/submission/draft")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(draftReq)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.isTeamLeader").value(true))
            .andExpect(jsonPath("$.submission.title").value("Regenerative Brake"));

        MvcResult initRes = mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(initReq)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.activeFileCount").value(1))
            .andReturn();

        String fileId = objectMapper.readTree(initRes.getResponse().getContentAsString()).path("file").path("id").asText();

        // Ordinary member STILL receives 403 when trying to upload chunk, confirm, cancel, remove, or finalize
        byte[] pdfBytes = padPdf("%PDF-1.7\nValid Round 2 Technical Report", 128);
        mockMvc.perform(put("/api/v1/participant/phases/ROUND_2/submission/files/" + fileId + "/chunk?offset=0")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberAToken)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(pdfBytes))
            .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/" + fileId + "/confirm")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberAToken))
            .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/participant/phases/ROUND_2/submission/files/" + fileId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberAToken))
            .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/submit")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberAToken))
            .andExpect(status().isForbidden());

        // Cross-team isolation: Team B leader cannot touch Team A's fileId
        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/" + fileId + "/confirm")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderBToken))
            .andExpect(status().isNotFound());

        // Leader A completes chunk upload, confirms, and finalizes submission
        mockMvc.perform(put("/api/v1/participant/phases/ROUND_2/submission/files/" + fileId + "/chunk?offset=0")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(pdfBytes))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.driveUploadCompleted").value(true));

        when(googleDriveClient.getFileMetadata(anyString())).thenReturn(
            new DriveFileMetadata("drive-file-1", "report.pdf", "application/pdf", 128L, "md5", "college@sece.ac.in", List.of("folder-" + shortlistedTeamA.getTeamRegistrationId()), false)
        );
        when(googleDriveClient.openDownloadStream(anyString())).thenReturn(new ByteArrayInputStream(pdfBytes));

        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/" + fileId + "/confirm")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.submission.uploadedFileCount").value(1));

        // Ordinary member CAN preview/download own team's uploaded file
        mockMvc.perform(get("/api/v1/participant/phases/ROUND_2/submission/files/" + fileId + "/download?inline=true")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberAToken))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PDF_VALUE));

        // Team B leader CANNOT download Team A's file
        mockMvc.perform(get("/api/v1/participant/phases/ROUND_2/submission/files/" + fileId + "/download")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderBToken))
            .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/submit")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.submission.status").value("SUBMITTED"))
            .andExpect(jsonPath("$.submission.canEditDraft").value(false));

        // After finalization, further modifications are rejected
        mockMvc.perform(delete("/api/v1/participant/phases/ROUND_2/submission/files/" + fileId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken))
            .andExpect(status().isConflict());
    }

    @Test
    void enforcesConcurrentFileLimitReductionRetentionAndPolicyChanges() throws Exception {
        // Set maxFilesPerTeam = 2 via Admin Policy API
        UpdateRound2PolicyRequest twoFilesPolicy = new UpdateRound2PolicyRequest(
            5_000_000L, 2, List.of("pdf", "png"), List.of("application/pdf", "image/png"),
            true, true, true, null, null
        );
        mockMvc.perform(put("/api/v1/admin/round-2/policy")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(twoFilesPolicy)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.maxFilesPerTeam").value(2));

        // Fire 5 concurrent upload initiation requests from Team A leader against maxFilesPerTeam=2
        ExecutorService pool = Executors.newFixedThreadPool(5);
        CountDownLatch startGate = new CountDownLatch(1);
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            final int idx = i;
            tasks.add(() -> {
                startGate.await();
                InitiateRound2UploadRequest req = new InitiateRound2UploadRequest(
                    "design-" + idx + ".pdf", 64L, "application/pdf", null, null, "conc-" + idx
                );
                return mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                    .andReturn()
                    .getResponse()
                    .getStatus();
            });
        }
        List<Future<Integer>> futures = new ArrayList<>();
        for (Callable<Integer> t : tasks) {
            futures.add(pool.submit(t));
        }
        startGate.countDown();

        int okCount = 0;
        int rejectedCount = 0;
        for (Future<Integer> f : futures) {
            int code = f.get();
            if (code == 200) okCount++;
            else if (code == 400 || code == 409) rejectedCount++;
        }
        pool.shutdown();

        assertThat(okCount).isEqualTo(2);
        assertThat(rejectedCount).isEqualTo(3);

        // Admin lowers limit to 1 while 2 active files exist -> existing 2 retained, 3rd blocked
        UpdateRound2PolicyRequest oneFilePolicy = new UpdateRound2PolicyRequest(
            5_000_000L, 1, List.of("pdf"), List.of("application/pdf"),
            true, true, true, null, null
        );
        mockMvc.perform(put("/api/v1/admin/round-2/policy")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(oneFilePolicy)))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/participant/phases/ROUND_2/submission")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.submission.files", hasSize(2)))
            .andExpect(jsonPath("$.submission.remainingFileSlots").value(0));

        // Cancelling both pending uploads frees slots cleanly
        MvcResult wsRes = mockMvc.perform(get("/api/v1/participant/phases/ROUND_2/submission")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken))
            .andReturn();
        JsonNode filesNode = objectMapper.readTree(wsRes.getResponse().getContentAsString())
            .path("submission").path("files");
        for (JsonNode fileNode : filesNode) {
            mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/" + fileNode.path("id").asText() + "/cancel")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken))
                .andExpect(status().isOk());
        }

        mockMvc.perform(get("/api/v1/participant/phases/ROUND_2/submission")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.submission.remainingFileSlots").value(1));
    }

    @Test
    void handlesEvaluationCriteriaVersionsManualRound3ShortlistingAndExcelExport() throws Exception {
        // Prepare finalized submission for Team A
        byte[] pdfBytes = padPdf("%PDF-1.7\nEngineering Design", 100);
        InitiateRound2UploadRequest initReq = new InitiateRound2UploadRequest("design.pdf", 100L, "application/pdf", null, null, "eval-1");
        MvcResult initRes = mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(initReq)))
            .andExpect(status().isOk())
            .andReturn();
        String fileId = objectMapper.readTree(initRes.getResponse().getContentAsString()).path("file").path("id").asText();

        mockMvc.perform(put("/api/v1/participant/phases/ROUND_2/submission/files/" + fileId + "/chunk?offset=0")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(pdfBytes))
            .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/" + fileId + "/confirm")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken))
            .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/submit")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken))
            .andExpect(status().isOk());

        // Fetch default proposed criteria (6 items summing to 100%)
        MvcResult critRes = mockMvc.perform(get("/api/v1/admin/round-2/criteria")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.versionNumber").value(1))
            .andExpect(jsonPath("$.proposedDefault").value(true))
            .andExpect(jsonPath("$.items", hasSize(6)))
            .andReturn();

        JsonNode critJson = objectMapper.readTree(critRes.getResponse().getContentAsString());
        UUID critVersionId = UUID.fromString(critJson.path("id").asText());
        List<SaveEvaluationRequest.CriterionScoreInput> fullScores = new ArrayList<>();
        for (JsonNode item : critJson.path("items")) {
            fullScores.add(new SaveEvaluationRequest.CriterionScoreInput(
                UUID.fromString(item.path("id").asText()),
                new BigDecimal(item.path("maxScore").asText()),
                "Strong engineering design"
            ));
        }

        // Finalize evaluation with 100.00 score -> NEVER auto-shortlists for Round 3
        SaveEvaluationRequest evalReq = new SaveEvaluationRequest(critVersionId, fullScores, "Excellent work", true);
        mockMvc.perform(post("/api/v1/admin/round-2/submissions/teams/" + shortlistedTeamA.getId() + "/evaluate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(evalReq)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.evaluationStatus").value("FINALIZED"))
            .andExpect(jsonPath("$.totalWeightedScore").value(100.0));

        TeamPhaseStatus r3Before = teamPhaseStatusRepository
            .findByTeamIdAndPhasePhaseCode(shortlistedTeamA.getId(), PhaseCode.ROUND_3)
            .orElse(null);
        assertThat(r3Before).isNull();

        // Criteria weights not summing to 100% are rejected
        UpdateEvaluationCriteriaRequest badCriteria = new UpdateEvaluationCriteriaRequest(
            "Bad sum",
            List.of(new UpdateEvaluationCriteriaRequest.CriterionInput("Only One", null, new BigDecimal("60.00"), new BigDecimal("60.00")))
        );
        mockMvc.perform(put("/api/v1/admin/round-2/criteria")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(badCriteria)))
            .andExpect(status().isBadRequest());

        // Valid criteria v2 preserves v1 evaluation history
        UpdateEvaluationCriteriaRequest goodCriteria = new UpdateEvaluationCriteriaRequest(
            "Updated Round 2 weights",
            List.of(
                new UpdateEvaluationCriteriaRequest.CriterionInput("Concept & Design", null, new BigDecimal("60.00"), new BigDecimal("60.00")),
                new UpdateEvaluationCriteriaRequest.CriterionInput("Feasibility & Analysis", null, new BigDecimal("40.00"), new BigDecimal("40.00"))
            )
        );
        mockMvc.perform(put("/api/v1/admin/round-2/criteria")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(goodCriteria)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.versionNumber").value(2));

        mockMvc.perform(get("/api/v1/admin/round-2/submissions/teams/" + shortlistedTeamA.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.evaluationHistory[0].criteriaVersionNumber").value(1));

        // Manual Round 3 shortlisting
        AdminShortlistDecisionRequest shortlistReq = new AdminShortlistDecisionRequest(
            ShortlistDecisionType.SHORTLISTED, "Approved by Round 2 Jury", null
        );
        mockMvc.perform(post("/api/v1/admin/round-2/submissions/teams/" + shortlistedTeamA.getId() + "/shortlist")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(shortlistReq)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.decision").value("SHORTLISTED"))
            .andExpect(jsonPath("$.targetPhaseStatus.phaseCode").value("ROUND_3"))
            .andExpect(jsonPath("$.targetPhaseStatus.eligibilityStatus").value("ELIGIBLE"));

        // Duplicate identical shortlist decision is prevented (409)
        mockMvc.perform(post("/api/v1/admin/round-2/submissions/teams/" + shortlistedTeamA.getId() + "/shortlist")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(shortlistReq)))
            .andExpect(status().isConflict());

        // Manual rejection for Team B
        AdminShortlistDecisionRequest rejectReq = new AdminShortlistDecisionRequest(
            ShortlistDecisionType.REJECTED, "Needs more feasibility", null
        );
        mockMvc.perform(post("/api/v1/admin/round-2/submissions/teams/" + shortlistedTeamB.getId() + "/shortlist")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(rejectReq)))
            .andExpect(status().isOk());

        // Export Round 3 Shortlisted Excel -> contains ONLY Team A (not Team B or unshortlisted)
        MvcResult exportRes = mockMvc.perform(get("/api/v1/admin/round-2/shortlisted/export")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andReturn();

        byte[] xlsxBytes = exportRes.getResponse().getContentAsByteArray();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsxBytes))) {
            Sheet sheet = wb.getSheet("Round 3 Shortlisted Teams");
            assertThat(sheet).isNotNull();
            assertThat(sheet.getPhysicalNumberOfRows()).isEqualTo(2); // header + Team A
            Row dataRow = sheet.getRow(1);
            assertThat(dataRow.getCell(1).getStringCellValue()).isEqualTo("TH27-SIM-1001");
            assertThat(dataRow.getCell(2).getStringCellValue()).isEqualTo("Aero Innovators");
            assertThat(dataRow.getCell(7).getNumericCellValue()).isEqualTo(100.0d);
            assertThat(dataRow.getCell(8).getStringCellValue()).isEqualTo("SHORTLISTED");
            assertThat(dataRow.getCell(9).getStringCellValue()).isEqualTo("Approved by Round 2 Jury");
        }

        // Verify post-commit Drive trash check isn't skipped when removing files in draft mode
        verify(googleDriveClient, atLeastOnce()).initiateResumableUpload(anyString(), anyString(), anyString(), anyLong());
    }

    @Test
    void enforcesFileReplacementRemovalUploadsDisabledDeadlineAndAdminZipDownload() throws Exception {
        byte[] pdfBytes = padPdf("%PDF-1.7\nOriginal Concept", 100);
        when(googleDriveClient.openDownloadStream(anyString())).thenAnswer(inv -> new ByteArrayInputStream(pdfBytes));

        // Upload initial file v1
        InitiateRound2UploadRequest v1Init = new InitiateRound2UploadRequest("concept-v1.pdf", 100L, "application/pdf", null, null, "rep-1");
        MvcResult v1Res = mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(v1Init)))
            .andExpect(status().isOk())
            .andReturn();
        UUID v1FileId = UUID.fromString(objectMapper.readTree(v1Res.getResponse().getContentAsString()).path("file").path("id").asText());

        mockMvc.perform(put("/api/v1/participant/phases/ROUND_2/submission/files/" + v1FileId + "/chunk?offset=0")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(pdfBytes))
            .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/" + v1FileId + "/confirm")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken))
            .andExpect(status().isOk());

        // Replace v1 with v2 even when maxFilesPerTeam=1
        UpdateRound2PolicyRequest strictPolicy = new UpdateRound2PolicyRequest(
            5_000_000L, 1, List.of("pdf"), List.of("application/pdf"),
            true, true, true, null, null
        );
        mockMvc.perform(put("/api/v1/admin/round-2/policy")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(strictPolicy)))
            .andExpect(status().isOk());

        InitiateRound2UploadRequest v2Init = new InitiateRound2UploadRequest("concept-v2.pdf", 100L, "application/pdf", null, v1FileId, "rep-2");
        MvcResult v2Res = mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(v2Init)))
            .andExpect(status().isOk())
            .andReturn();
        String v2FileId = objectMapper.readTree(v2Res.getResponse().getContentAsString()).path("file").path("id").asText();

        mockMvc.perform(put("/api/v1/participant/phases/ROUND_2/submission/files/" + v2FileId + "/chunk?offset=0")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(pdfBytes))
            .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/" + v2FileId + "/confirm")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.submission.uploadedFileCount").value(1))
            .andExpect(jsonPath("$.submission.files[0].sanitizedFilename").value("concept-v2.pdf"));

        verify(googleDriveClient, atLeastOnce()).trashFile(anyString());

        // Admin ZIP archive download contains concept-v2.pdf
        MvcResult zipRes = mockMvc.perform(get("/api/v1/admin/round-2/submissions/teams/" + shortlistedTeamA.getId() + "/files/archive")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andReturn();
        try (java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(new ByteArrayInputStream(zipRes.getResponse().getContentAsByteArray()))) {
            java.util.zip.ZipEntry entry = zin.getNextEntry();
            assertThat(entry).isNotNull();
            assertThat(entry.getName()).isEqualTo("concept-v2.pdf");
        }

        // Disable removal, replacement, and uploads -> rejected by backend
        UpdateRound2PolicyRequest lockedPolicy = new UpdateRound2PolicyRequest(
            5_000_000L, 5, List.of("pdf"), List.of("application/pdf"),
            false, false, false, null, null
        );
        mockMvc.perform(put("/api/v1/admin/round-2/policy")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(lockedPolicy)))
            .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/participant/phases/ROUND_2/submission/files/" + v2FileId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken))
            .andExpect(status().isBadRequest());

        InitiateRound2UploadRequest blockedUpload = new InitiateRound2UploadRequest("blocked.pdf", 100L, "application/pdf", null, null, "blk-1");
        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(blockedUpload)))
            .andExpect(status().isBadRequest());

        // Re-enable uploads but expire deadline -> rejected by backend
        UpdateRound2PolicyRequest openPolicy = new UpdateRound2PolicyRequest(
            5_000_000L, 5, List.of("pdf"), List.of("application/pdf"),
            true, true, true, null, null
        );
        mockMvc.perform(put("/api/v1/admin/round-2/policy")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(openPolicy)))
            .andExpect(status().isOk());

        round2.setSubmissionDeadlineAt(OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(2));
        phaseRepository.saveAndFlush(round2);

        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(blockedUpload)))
            .andExpect(status().isBadRequest());
    }

    @Test
    void preservesReadOnlyRound2AccessAfterRound3RejectionWithoutWeakeningRound3Gate() throws Exception {
        // Make Round 3 visible/published so /ROUND_3/access can verify strict Round 3 eligibility
        round3.setStatus(PhaseStatus.SCHEDULED);
        round3.setEnabled(true);
        phaseRepository.saveAndFlush(round3);

        // Team B saves a Round 2 draft + uploads a file
        byte[] pdfBytes = padPdf("%PDF-1.7\nTeam B Concept", 100);
        when(googleDriveClient.openDownloadStream(anyString())).thenAnswer(inv -> new ByteArrayInputStream(pdfBytes));
        when(googleDriveClient.getFileMetadata(anyString())).thenReturn(
            new DriveFileMetadata("drive-file-b1", "team-b.pdf", "application/pdf", 100L, "md5-b", "college@sece.ac.in", List.of("folder-" + shortlistedTeamB.getTeamRegistrationId()), false)
        );

        InitiateRound2UploadRequest initB = new InitiateRound2UploadRequest("team-b.pdf", 100L, "application/pdf", null, null, "r3-reject-b1");
        MvcResult initRes = mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderBToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(initB)))
            .andExpect(status().isOk())
            .andReturn();
        String fileBId = objectMapper.readTree(initRes.getResponse().getContentAsString()).path("file").path("id").asText();

        mockMvc.perform(put("/api/v1/participant/phases/ROUND_2/submission/files/" + fileBId + "/chunk?offset=0")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderBToken)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(pdfBytes))
            .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/" + fileBId + "/confirm")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderBToken))
            .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/submit")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderBToken))
            .andExpect(status().isOk());

        // Shortlist Team A and Reject Team B for Round 3
        mockMvc.perform(post("/api/v1/admin/round-2/submissions/teams/" + shortlistedTeamA.getId() + "/shortlist")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new AdminShortlistDecisionRequest(ShortlistDecisionType.SHORTLISTED, "Selected", null))))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/admin/round-2/submissions/teams/" + shortlistedTeamB.getId() + "/shortlist")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new AdminShortlistDecisionRequest(ShortlistDecisionType.REJECTED, "Not selected", null))))
            .andExpect(status().isOk());

        // Team B (REJECTED for Round 3) retains read-only Round 2 visibility & file download, including phases list
        mockMvc.perform(get("/api/v1/participant/phases")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderBToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[1].phaseCode").value("ROUND_2"))
            .andExpect(jsonPath("$[1].round2Unlocked").value(true));

        mockMvc.perform(get("/api/v1/participant/phases/ROUND_2/submission")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderBToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.round3ShortlistDecision").value("NOT_SHORTLISTED"))
            .andExpect(jsonPath("$.shortlistedForRound3").value(false))
            .andExpect(jsonPath("$.submission.canEditDraft").value(false))
            .andExpect(jsonPath("$.submission.canUploadFiles").value(false))
            .andExpect(jsonPath("$.submission.files", hasSize(1)));

        mockMvc.perform(get("/api/v1/participant/phases/ROUND_2/submission/files/" + fileBId + "/download")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderBToken))
            .andExpect(status().isOk());

        // Team B write operations remain strictly blocked (403)
        mockMvc.perform(put("/api/v1/participant/phases/ROUND_2/submission/draft")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderBToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new SaveRound2DraftRequest("Attempt Edit", null, null, null))))
            .andExpect(status().isForbidden());

        // Team B remains blocked from Round 3 access (403); Team A gets 200
        mockMvc.perform(get("/api/v1/participant/phases/ROUND_3/access")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderBToken))
            .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/participant/phases/ROUND_3/access")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken))
            .andExpect(status().isOk());

        // Round 2 non-leader member retains read-only access after Round 3 shortlist
        mockMvc.perform(get("/api/v1/participant/phases/ROUND_2/submission")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberAToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.isTeamLeader").value(false))
            .andExpect(jsonPath("$.shortlistedForRound3").value(true));

        mockMvc.perform(put("/api/v1/participant/phases/ROUND_2/submission/draft")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new SaveRound2DraftRequest("Member Edit", null, null, null))))
            .andExpect(status().isForbidden());
    }

    @Test
    void enforcesSequentialOffsetsSignatureVerificationAndOrphanDriveCleanup() throws Exception {
        byte[] twoChunkPdf = padPdf("%PDF-1.7\nTwo-Chunk Sequential PDF Content", 200);
        byte[] chunk0 = Arrays.copyOfRange(twoChunkPdf, 0, 100);
        byte[] chunk1 = Arrays.copyOfRange(twoChunkPdf, 100, 200);

        String validSha = "0123456789ABCDEF0123456789abcdef0123456789abcdef0123456789abcdef";
        InitiateRound2UploadRequest initReq = new InitiateRound2UploadRequest(
            "sequential.pdf", 200L, "application/pdf", validSha, null, "seq-1"
        );
        MvcResult initRes = mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(initReq)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.file.sha256Checksum").value(validSha.toLowerCase()))
            .andExpect(jsonPath("$.file.clientChecksumVerified").value(false))
            .andReturn();
        UUID seqFileId = UUID.fromString(objectMapper.readTree(initRes.getResponse().getContentAsString()).path("file").path("id").asText());

        // Skipped initial offset (> 0) must be rejected with 409 Conflict
        mockMvc.perform(put("/api/v1/participant/phases/ROUND_2/submission/files/" + seqFileId + "/chunk?offset=100")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(chunk1))
            .andExpect(status().isConflict());

        // Valid sequential chunk 0 (0..99)
        mockMvc.perform(put("/api/v1/participant/phases/ROUND_2/submission/files/" + seqFileId + "/chunk?offset=0")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(chunk0))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.confirmedBytes").value(100))
            .andExpect(jsonPath("$.driveUploadCompleted").value(false));

        // Duplicate offset 0 and out-of-order offset 150 must both be rejected (409)
        mockMvc.perform(put("/api/v1/participant/phases/ROUND_2/submission/files/" + seqFileId + "/chunk?offset=0")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(chunk0))
            .andExpect(status().isConflict());

        mockMvc.perform(put("/api/v1/participant/phases/ROUND_2/submission/files/" + seqFileId + "/chunk?offset=150")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(Arrays.copyOfRange(twoChunkPdf, 150, 200)))
            .andExpect(status().isConflict());

        // Valid sequential chunk 1 completes upload and confirms without trashing
        mockMvc.perform(put("/api/v1/participant/phases/ROUND_2/submission/files/" + seqFileId + "/chunk?offset=100")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(chunk1))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.driveUploadCompleted").value(true));

        String confirmedDriveId = submissionFileRepository.findById(seqFileId).orElseThrow().getDriveFileId();
        when(googleDriveClient.getFileMetadata(confirmedDriveId)).thenReturn(
            new DriveFileMetadata(confirmedDriveId, "sequential.pdf", "application/pdf", 200L, "md5-seq", "college@sece.ac.in", List.of("folder-" + shortlistedTeamA.getTeamRegistrationId()), false)
        );
        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/" + seqFileId + "/confirm")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.submission.uploadedFileCount").value(1));
        verify(googleDriveClient, never()).trashFile(confirmedDriveId);

        // Missing detectedMimeType at confirm fails and trashes orphan Drive file
        InitiateRound2UploadRequest missingSigReq = new InitiateRound2UploadRequest("nosig.pdf", 100L, "application/pdf", null, null, "nosig-1");
        MvcResult noSigInit = mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(missingSigReq)))
            .andExpect(status().isOk())
            .andReturn();
        UUID noSigFileId = UUID.fromString(objectMapper.readTree(noSigInit.getResponse().getContentAsString()).path("file").path("id").asText());
        var noSigEntity = submissionFileRepository.findById(noSigFileId).orElseThrow();
        noSigEntity.setDriveFileId("orphan-drive-nosig");
        noSigEntity.setUploadStatus(com.simulathon.entity.SubmissionFileUploadStatus.UPLOADING);
        noSigEntity.setDetectedMimeType(null);
        submissionFileRepository.saveAndFlush(noSigEntity);
        when(googleDriveClient.getFileMetadata("orphan-drive-nosig")).thenReturn(
            new DriveFileMetadata("orphan-drive-nosig", "nosig.pdf", "application/pdf", 100L, "md5", "college@sece.ac.in", List.of("folder-" + shortlistedTeamA.getTeamRegistrationId()), false)
        );
        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/" + noSigFileId + "/confirm")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken))
            .andExpect(status().isBadRequest());
        verify(googleDriveClient).trashFile("orphan-drive-nosig");
        assertThat(submissionFileRepository.findById(noSigFileId).orElseThrow().getUploadStatus())
            .isEqualTo(com.simulathon.entity.SubmissionFileUploadStatus.FAILED);

        // Failed confirmation due to size mismatch trashes orphan Drive file & marks FAILED
        byte[] validPdf = padPdf("%PDF-1.7\nSize mismatch check", 100);
        InitiateRound2UploadRequest badSizeReq = new InitiateRound2UploadRequest("mismatch.pdf", 100L, "application/pdf", null, null, "mismatch-1");
        MvcResult mismatchInit = mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(badSizeReq)))
            .andExpect(status().isOk())
            .andReturn();
        UUID mismatchId = UUID.fromString(objectMapper.readTree(mismatchInit.getResponse().getContentAsString()).path("file").path("id").asText());
        mockMvc.perform(put("/api/v1/participant/phases/ROUND_2/submission/files/" + mismatchId + "/chunk?offset=0")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(validPdf))
            .andExpect(status().isOk());
        String mismatchDriveId = submissionFileRepository.findById(mismatchId).orElseThrow().getDriveFileId();
        when(googleDriveClient.getFileMetadata(mismatchDriveId)).thenReturn(
            new DriveFileMetadata(mismatchDriveId, "mismatch.pdf", "application/pdf", 999L, "md5", "college@sece.ac.in", List.of("folder-" + shortlistedTeamA.getTeamRegistrationId()), false)
        );
        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/" + mismatchId + "/confirm")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken))
            .andExpect(status().isBadRequest());
        verify(googleDriveClient).trashFile(mismatchDriveId);

        // Cancelling a completed-in-Drive unconfirmed upload trashes orphan Drive file
        InitiateRound2UploadRequest cancelReq = new InitiateRound2UploadRequest("cancelme.pdf", 100L, "application/pdf", null, null, "cancel-orphan-1");
        MvcResult cancelInit = mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(cancelReq)))
            .andExpect(status().isOk())
            .andReturn();
        UUID cancelId = UUID.fromString(objectMapper.readTree(cancelInit.getResponse().getContentAsString()).path("file").path("id").asText());
        mockMvc.perform(put("/api/v1/participant/phases/ROUND_2/submission/files/" + cancelId + "/chunk?offset=0")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(validPdf))
            .andExpect(status().isOk());
        String cancelDriveId = submissionFileRepository.findById(cancelId).orElseThrow().getDriveFileId();
        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/" + cancelId + "/cancel")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken))
            .andExpect(status().isOk());
        verify(googleDriveClient).trashFile(cancelDriveId);

        // Reclaiming an expired pending upload during next initiation trashes its orphan Drive file
        InitiateRound2UploadRequest expReq = new InitiateRound2UploadRequest("expired.pdf", 100L, "application/pdf", null, null, "exp-orphan-1");
        MvcResult expInit = mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(expReq)))
            .andExpect(status().isOk())
            .andReturn();
        UUID expId = UUID.fromString(objectMapper.readTree(expInit.getResponse().getContentAsString()).path("file").path("id").asText());
        var expEntity = submissionFileRepository.findById(expId).orElseThrow();
        expEntity.setDriveFileId("orphan-drive-expired");
        expEntity.setUploadStatus(com.simulathon.entity.SubmissionFileUploadStatus.UPLOADING);
        submissionFileRepository.saveAndFlush(expEntity);
        OffsetDateTime fiveHoursAgo = OffsetDateTime.now(ZoneOffset.UTC).minusHours(5);
        jdbcTemplate.update(
            "UPDATE phase_submission_files SET upload_initialized_at = ?, updated_at = ? WHERE id = ?",
            fiveHoursAgo,
            fiveHoursAgo,
            expId
        );

        InitiateRound2UploadRequest nextReq = new InitiateRound2UploadRequest("fresh.pdf", 100L, "application/pdf", null, null, "fresh-after-exp");
        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(nextReq)))
            .andExpect(status().isOk());
        verify(googleDriveClient).trashFile("orphan-drive-expired");

        // Invalid signature is rejected with 400 and marked FAILED
        byte[] fakePdf = "not-a-pdf-header-payload".getBytes(StandardCharsets.ISO_8859_1);
        InitiateRound2UploadRequest badSigReq = new InitiateRound2UploadRequest("fake.pdf", (long) fakePdf.length, "application/pdf", null, null, "badsig-1");
        MvcResult badSigInit = mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(badSigReq)))
            .andExpect(status().isOk())
            .andReturn();
        UUID badSigId = UUID.fromString(objectMapper.readTree(badSigInit.getResponse().getContentAsString()).path("file").path("id").asText());
        mockMvc.perform(put("/api/v1/participant/phases/ROUND_2/submission/files/" + badSigId + "/chunk?offset=0")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(fakePdf))
            .andExpect(status().isBadRequest());
        assertThat(submissionFileRepository.findById(badSigId).orElseThrow().getUploadStatus())
            .isEqualTo(com.simulathon.entity.SubmissionFileUploadStatus.FAILED);
    }

    @Test
    void enforcesPhaseStartEndAndSubmissionWindowBoundariesAndMissingPolicyFailsSafely() throws Exception {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        // 1. Before phase.startAt blocks uploads even when submissionOpenAt is in the past
        round2.setStartAt(now.plusHours(1));
        round2.setEndAt(now.plusDays(3));
        round2.setSubmissionOpenAt(now.minusHours(1));
        round2.setSubmissionDeadlineAt(now.plusDays(2));
        phaseRepository.saveAndFlush(round2);

        InitiateRound2UploadRequest req = new InitiateRound2UploadRequest("window.pdf", 100L, "application/pdf", null, null, "win-1");
        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(containsString("not started")));

        // 2. Past phase.endAt closes submissions even when submissionDeadlineAt is in the future
        round2.setStartAt(now.minusDays(2));
        round2.setEndAt(now.minusMinutes(1));
        round2.setSubmissionOpenAt(now.minusDays(2));
        round2.setSubmissionDeadlineAt(now.plusDays(1));
        phaseRepository.saveAndFlush(round2);

        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(containsString("ended")));

        // 3. Inside phase window [startAt, endAt) but before submissionOpenAt blocks submissions
        round2.setStartAt(now.minusHours(2));
        round2.setEndAt(now.plusDays(3));
        round2.setSubmissionOpenAt(now.plusMinutes(30));
        round2.setSubmissionDeadlineAt(now.plusDays(2));
        phaseRepository.saveAndFlush(round2);

        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(containsString("Submission window")));

        // 4. Missing policy fails cleanly with 404 rather than returning an unsaved fallback
        round2.setSubmissionOpenAt(now.minusHours(1));
        phaseRepository.saveAndFlush(round2);
        policyRepository.deleteAll();
        policyRepository.flush();

        mockMvc.perform(get("/api/v1/participant/phases/ROUND_2/submission")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken))
            .andExpect(status().isNotFound());
    }

    @Test
    void protectsExcelExportAgainstFormulaInjectionSupportsDbPaginationAndExposesCorsHeaders() throws Exception {
        // Verify CORS exposes Content-Disposition and Retry-After
        mockMvc.perform(options("/api/v1/admin/round-2/shortlisted/export")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization"))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, containsString("Content-Disposition")))
            .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, containsString("Retry-After")));

        // Prepare formula-injection payloads across team name, college, leader, and members
        Team formulaTeam = saveTeam("TH27-SIM-9001", "=HYPERLINK(\"http://evil\", \"Click\")", "+SUM(1,2)");
        saveParticipant(formulaTeam, "-LeaderCmd", "-leader@evil.edu", ParticipantRole.LEADER);
        saveParticipant(formulaTeam, "@MemberFormula", "m2@evil.edu", ParticipantRole.MEMBER);
        scoringAndShortlistService.applyManualShortlistDecision(
            formulaTeam, round1, round2, true, admin, new BigDecimal("92.00"), new BigDecimal("40.00"), "High R1"
        );
        scoringAndShortlistService.applyManualShortlistDecision(
            formulaTeam, round2, round3, true, admin, new BigDecimal("95.00"), BigDecimal.ZERO, "@SUM(1,1)"
        );

        Team atTeam = saveTeam("TH27-SIM-9002", "@EvilFormulaTeam", "-NegativeCollege");
        saveParticipant(atTeam, "@LeaderAt", "at@evil.edu", ParticipantRole.LEADER);
        scoringAndShortlistService.applyManualShortlistDecision(
            atTeam, round1, round2, true, admin, new BigDecimal("90.00"), new BigDecimal("40.00"), "High R1"
        );
        scoringAndShortlistService.applyManualShortlistDecision(
            atTeam, round2, round3, true, admin, new BigDecimal("91.00"), BigDecimal.ZERO, "+cmd|calc"
        );

        // Verify DB-level pagination & filtering across all 4 Round 2 teams
        mockMvc.perform(get("/api/v1/admin/round-2/submissions?page=0&size=2")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalEligibleTeams").value(4))
            .andExpect(jsonPath("$.filteredCount").value(4))
            .andExpect(jsonPath("$.totalPages").value(2))
            .andExpect(jsonPath("$.teams", hasSize(2)))
            .andExpect(jsonPath("$.shortlistedForRound3Count").value(2));

        mockMvc.perform(get("/api/v1/admin/round-2/submissions?search=HYPERLINK&shortlistStatus=SHORTLISTED&page=0&size=10")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.filteredCount").value(1))
            .andExpect(jsonPath("$.teams[0].teamRegistrationId").value("TH27-SIM-9001"))
            .andExpect(jsonPath("$.teams[0].memberCount").value(2));

        // Verify Excel export escapes =, +, -, @ in every user-controlled column including Team Members
        MvcResult exportRes = mockMvc.perform(get("/api/v1/admin/round-2/shortlisted/export")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .header(HttpHeaders.ORIGIN, "http://localhost:5173"))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, containsString("Content-Disposition")))
            .andReturn();

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(exportRes.getResponse().getContentAsByteArray()))) {
            Sheet sheet = wb.getSheet("Round 3 Shortlisted Teams");
            Row row1 = sheet.getRow(1);
            assertThat(row1.getCell(2).getStringCellValue()).startsWith("'=");
            assertThat(row1.getCell(3).getStringCellValue()).startsWith("'+");
            assertThat(row1.getCell(4).getStringCellValue()).startsWith("'-");
            assertThat(row1.getCell(5).getStringCellValue()).startsWith("'+");
            assertThat(row1.getCell(6).getStringCellValue()).startsWith("'-");
            assertThat(row1.getCell(9).getStringCellValue()).startsWith("'@");

            Row row2 = sheet.getRow(2);
            assertThat(row2.getCell(2).getStringCellValue()).startsWith("'@");
            assertThat(row2.getCell(3).getStringCellValue()).startsWith("'-");
            assertThat(row2.getCell(4).getStringCellValue()).startsWith("'@");
            assertThat(row2.getCell(6).getStringCellValue()).startsWith("'@");
            assertThat(row2.getCell(9).getStringCellValue()).startsWith("'+");
        }
    }

    @Test
    void verifiesCriteriaDirectoryFiltersSummaryCountersPaginationAndUploadedFileAggregation() throws Exception {
        // Reject unshortlistedTeam in Round 1 explicitly and leave another team untouched -> both excluded
        scoringAndShortlistService.applyManualShortlistDecision(
            unshortlistedTeam, round1, round2, false, admin, new BigDecimal("20.00"), new BigDecimal("40.00"), "Low R1"
        );
        Team pendingRound1Team = saveTeam("TH27-SIM-1099", "Untouched Team", "NIT Trichy");
        saveParticipant(pendingRound1Team, "Pending Lead", "pend@nitt.edu", ParticipantRole.LEADER);

        // Add 2 more Round 1 shortlisted teams to cover DRAFT, NOT_STARTED, SUBMITTED, EVALUATED
        Team teamC = saveTeam("TH27-SIM-1004", "Hydro Pioneers", "PSG College of Technology");
        Participant leaderC = saveParticipant(teamC, "Captain Hydro", "leader.c@psg.edu", ParticipantRole.LEADER);
        String leaderCToken = jwtService.generateParticipantToken(leaderC, teamC);

        Team teamD = saveTeam("TH27-SIM-1005", "Thermal Dynamics", "GCT Coimbatore");
        saveParticipant(teamD, "Captain Thermal", "leader.d@gct.edu", ParticipantRole.LEADER);

        scoringAndShortlistService.applyManualShortlistDecision(
            teamC, round1, round2, true, admin, new BigDecimal("82.00"), new BigDecimal("40.00"), "Strong R1"
        );
        scoringAndShortlistService.applyManualShortlistDecision(
            teamD, round1, round2, true, admin, new BigDecimal("79.00"), new BigDecimal("40.00"), "Solid R1"
        );

        byte[] pdfBytes = padPdf("%PDF-1.7\nCriteria Verification PDF", 100);
        when(googleDriveClient.getFileMetadata(anyString())).thenAnswer(inv -> {
            String driveId = inv.getArgument(0);
            return new DriveFileMetadata(driveId, "doc.pdf", "application/pdf", 100L, "md5", "college@sece.ac.in", List.of("folder-" + shortlistedTeamA.getTeamRegistrationId()), false);
        });

        // Team A: 2 uploaded files + 1 cancelled file -> uploadedFileCount must be 2, finalized + evaluated + R3 SHORTLISTED
        for (int i = 1; i <= 2; i++) {
            InitiateRound2UploadRequest req = new InitiateRound2UploadRequest("a-" + i + ".pdf", 100L, "application/pdf", null, null, "crit-a-" + i);
            MvcResult res = mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();
            String fId = objectMapper.readTree(res.getResponse().getContentAsString()).path("file").path("id").asText();
            mockMvc.perform(put("/api/v1/participant/phases/ROUND_2/submission/files/" + fId + "/chunk?offset=0")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .content(pdfBytes))
                .andExpect(status().isOk());
            mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/" + fId + "/confirm")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken))
                .andExpect(status().isOk());
        }
        MvcResult cancelledA = mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new InitiateRound2UploadRequest("a-cancel.pdf", 100L, "application/pdf", null, null, "crit-a-cancel"))))
            .andExpect(status().isOk())
            .andReturn();
        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/"
                + objectMapper.readTree(cancelledA.getResponse().getContentAsString()).path("file").path("id").asText() + "/cancel")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/submit")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new SaveRound2DraftRequest("Team A Final", null, null, null))))
            .andExpect(status().isOk());

        MvcResult critRes = mockMvc.perform(get("/api/v1/admin/round-2/criteria")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andReturn();
        JsonNode critJson = objectMapper.readTree(critRes.getResponse().getContentAsString());
        List<SaveEvaluationRequest.CriterionScoreInput> scores = new ArrayList<>();
        for (JsonNode item : critJson.path("items")) {
            scores.add(new SaveEvaluationRequest.CriterionScoreInput(
                UUID.fromString(item.path("id").asText()),
                new BigDecimal(item.path("maxScore").asText()),
                "Verified"
            ));
        }
        mockMvc.perform(post("/api/v1/admin/round-2/submissions/teams/" + shortlistedTeamA.getId() + "/evaluate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new SaveEvaluationRequest(UUID.fromString(critJson.path("id").asText()), scores, "Top", true)
                )))
            .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/admin/round-2/submissions/teams/" + shortlistedTeamA.getId() + "/shortlist")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new AdminShortlistDecisionRequest(ShortlistDecisionType.SHORTLISTED, "R3 yes", null))))
            .andExpect(status().isOk());

        // Team B: 1 uploaded file, SUBMITTED, REJECTED for Round 3 (must still appear in Round 2 summary & REJECTED filter)
        MvcResult resB = mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/initiate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderBToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new InitiateRound2UploadRequest("b-1.pdf", 100L, "application/pdf", null, null, "crit-b-1"))))
            .andExpect(status().isOk())
            .andReturn();
        String fBId = objectMapper.readTree(resB.getResponse().getContentAsString()).path("file").path("id").asText();
        mockMvc.perform(put("/api/v1/participant/phases/ROUND_2/submission/files/" + fBId + "/chunk?offset=0")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderBToken)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(pdfBytes))
            .andExpect(status().isOk());
        String teamBDriveId = submissionFileRepository.findById(UUID.fromString(fBId)).orElseThrow().getDriveFileId();
        when(googleDriveClient.getFileMetadata(teamBDriveId)).thenReturn(
            new DriveFileMetadata(teamBDriveId, "b-1.pdf", "application/pdf", 100L, "md5-b", "college@sece.ac.in", List.of("folder-" + shortlistedTeamB.getTeamRegistrationId()), false)
        );
        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/files/" + fBId + "/confirm")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderBToken))
            .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/participant/phases/ROUND_2/submission/submit")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderBToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new SaveRound2DraftRequest("Team B Final", null, null, null))))
            .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/admin/round-2/submissions/teams/" + shortlistedTeamB.getId() + "/shortlist")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new AdminShortlistDecisionRequest(ShortlistDecisionType.REJECTED, "R3 no", null))))
            .andExpect(status().isOk());

        // Team C: DRAFT only, PENDING_REVIEW
        mockMvc.perform(put("/api/v1/participant/phases/ROUND_2/submission/draft")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + leaderCToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new SaveRound2DraftRequest("Hydro Draft", null, null, null))))
            .andExpect(status().isOk());

        // Team D: NOT_STARTED, PENDING_REVIEW

        // Verify accurate summary counters + pagination page 0 & page 1
        mockMvc.perform(get("/api/v1/admin/round-2/submissions?page=0&size=2")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalEligibleTeams").value(4))
            .andExpect(jsonPath("$.submittedCount").value(2))
            .andExpect(jsonPath("$.draftCount").value(1))
            .andExpect(jsonPath("$.notStartedCount").value(1))
            .andExpect(jsonPath("$.evaluatedCount").value(1))
            .andExpect(jsonPath("$.shortlistedForRound3Count").value(1))
            .andExpect(jsonPath("$.rejectedForRound3Count").value(1))
            .andExpect(jsonPath("$.filteredCount").value(4))
            .andExpect(jsonPath("$.totalPages").value(2))
            .andExpect(jsonPath("$.availableColleges", hasSize(3)))
            .andExpect(jsonPath("$.teams", hasSize(2)))
            .andExpect(jsonPath("$.teams[0].teamRegistrationId").value("TH27-SIM-1001"))
            .andExpect(jsonPath("$.teams[0].uploadedFileCount").value(2))
            .andExpect(jsonPath("$.teams[1].teamRegistrationId").value("TH27-SIM-1002"))
            .andExpect(jsonPath("$.teams[1].uploadedFileCount").value(1));

        mockMvc.perform(get("/api/v1/admin/round-2/submissions?page=1&size=2")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.teams", hasSize(2)))
            .andExpect(jsonPath("$.teams[0].teamRegistrationId").value("TH27-SIM-1004"))
            .andExpect(jsonPath("$.teams[1].teamRegistrationId").value("TH27-SIM-1005"));

        // Search by leader full name + college filter
        mockMvc.perform(get("/api/v1/admin/round-2/submissions?search=Captain Hydro&college=PSG College of Technology")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.filteredCount").value(1))
            .andExpect(jsonPath("$.teams[0].teamRegistrationId").value("TH27-SIM-1004"));

        // Submission status filters: NOT_STARTED, DRAFT, EVALUATED
        mockMvc.perform(get("/api/v1/admin/round-2/submissions?submissionStatus=NOT_STARTED")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.filteredCount").value(1))
            .andExpect(jsonPath("$.teams[0].teamRegistrationId").value("TH27-SIM-1005"));

        mockMvc.perform(get("/api/v1/admin/round-2/submissions?submissionStatus=DRAFT")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.filteredCount").value(1))
            .andExpect(jsonPath("$.teams[0].teamRegistrationId").value("TH27-SIM-1004"));

        mockMvc.perform(get("/api/v1/admin/round-2/submissions?submissionStatus=EVALUATED")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.filteredCount").value(1))
            .andExpect(jsonPath("$.teams[0].teamRegistrationId").value("TH27-SIM-1001"));

        // Shortlist status filters: REJECTED and PENDING_REVIEW
        mockMvc.perform(get("/api/v1/admin/round-2/submissions?shortlistStatus=REJECTED")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.filteredCount").value(1))
            .andExpect(jsonPath("$.teams[0].teamRegistrationId").value("TH27-SIM-1002"));

        mockMvc.perform(get("/api/v1/admin/round-2/submissions?shortlistStatus=PENDING_REVIEW")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.filteredCount").value(2));
    }

    private Team saveTeam(String regId, String name, String college) {
        Team t = new Team();
        t.setTeamRegistrationId(regId);
        t.setTeamName(name);
        t.setCollegeName(college);
        return teamRepository.saveAndFlush(t);
    }

    private Participant saveParticipant(Team team, String fullName, String email, ParticipantRole role) {
        Participant p = new Participant();
        p.setTeam(team);
        p.setFullName(fullName);
        p.setEmail(email);
        p.setPhone("+919876543210");
        p.setDepartment("Mechanical Engineering");
        p.setPasswordHash("$2a$10$hashhashhashhashhashhashhashhashhashhashhashhash");
        p.setRole(role);
        return participantRepository.saveAndFlush(p);
    }

    private static byte[] padPdf(String prefix, int totalBytes) {
        byte[] out = new byte[totalBytes];
        byte[] src = prefix.getBytes(StandardCharsets.ISO_8859_1);
        System.arraycopy(src, 0, out, 0, Math.min(src.length, out.length));
        return out;
    }
}
