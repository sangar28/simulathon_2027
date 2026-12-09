package com.simulathon.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simulathon.dto.AdminPhaseUpsertRequest;
import com.simulathon.dto.AdminQuizCreateRequest;
import com.simulathon.dto.AdminQuizUpdateRequest;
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
import com.simulathon.repository.QuizImportRepository;
import com.simulathon.repository.QuizQuestionRepository;
import com.simulathon.repository.QuizRepository;
import com.simulathon.repository.TeamQuizResultRepository;
import com.simulathon.repository.TeamRepository;
import com.simulathon.security.JwtService;
import com.simulathon.service.QuizExcelImportService;
import com.simulathon.service.QuizQuestionDomainService;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "DB_URL=jdbc:h2:mem:admin_quiz_integration;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "DB_USERNAME=sa",
    "DB_PASSWORD=",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false",
    "app.quiz.expiry-sweeper.enabled=false",
    "app.quiz.import-settings.max-file-size-bytes=65536",
    "app.security.jwt.secret=simulathon-test-jwt-signing-key-minimum-64-bytes-long-for-security!"
})
class AdminQuizControllerIntegrationTest {

    private static final String XLSX_MIME =
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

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
    private QuizImportRepository importRepository;

    @Autowired
    private QuizAttemptRepository attemptRepository;

    @Autowired
    private QuizAttemptAnswerRepository attemptAnswerRepository;

    @Autowired
    private QuizAttemptEventRepository attemptEventRepository;

    @Autowired
    private TeamQuizResultRepository teamQuizResultRepository;

    @Autowired
    private QuizQuestionDomainService questionDomainService;

    private Admin admin;
    private Participant participant;
    private String adminToken;
    private String participantToken;

    @BeforeEach
    void setUp() {
        teamQuizResultRepository.deleteAll();
        attemptEventRepository.deleteAll();
        attemptAnswerRepository.deleteAll();
        attemptRepository.deleteAll();
        questionRepository.deleteAll();
        importRepository.deleteAll();
        quizRepository.deleteAll();
        phaseRepository.deleteAll();
        participantRepository.deleteAll();
        teamRepository.deleteAll();
        adminRepository.deleteAll();

        admin = new Admin();
        admin.setUsername("quizmaster");
        admin.setPasswordHash("$2a$12$dummyAdminHashForQuizIntegration1234567890123456");
        admin.setActive(true);
        admin = adminRepository.saveAndFlush(admin);

        Team team = new Team();
        team.setTeamRegistrationId("TH27-SIM-0050");
        team.setTeamName("Delta Mechanics");
        team.setCollegeName("PSG College of Technology");
        team = teamRepository.saveAndFlush(team);

        participant = new Participant();
        participant.setTeam(team);
        participant.setFullName("Karthik Rao");
        participant.setEmail("karthik@psgtech.ac.in");
        participant.setPhone("9876543210");
        participant.setDepartment("Mechanical");
        participant.setPasswordHash("$2a$12$dummyParticipantHashForQuizIntegration1234567890");
        participant.setRole(ParticipantRole.LEADER);
        participant = participantRepository.saveAndFlush(participant);

        adminToken = jwtService.generateAdminToken(admin);
        participantToken = jwtService.generateParticipantToken(participant, team);
    }

    @Test
    void enforcesAdminRoleOnQuizAndImportEndpoints() throws Exception {
        mockMvc.perform(get("/api/v1/admin/quizzes"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(
                get("/api/v1/admin/quizzes")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + participantToken)
            )
            .andExpect(status().isForbidden());

        mockMvc.perform(
                get("/api/v1/admin/quizzes/template")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + participantToken)
            )
            .andExpect(status().isForbidden());
    }

    @Test
    void generatesDownloadableExcelTemplateWithExpectedHeaders() throws Exception {
        MvcResult result = mockMvc.perform(
                get("/api/v1/admin/quizzes/template")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, containsString(XLSX_MIME)))
            .andExpect(header().string(
                HttpHeaders.CONTENT_DISPOSITION,
                containsString(QuizExcelImportService.TEMPLATE_FILENAME)
            ))
            .andReturn();

        byte[] bytes = result.getResponse().getContentAsByteArray();
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            assertThat(workbook.getNumberOfSheets()).isEqualTo(2);
            Sheet sheet = workbook.getSheet("Questions");
            assertThat(sheet).isNotNull();
            Row header = sheet.getRow(0);
            for (int i = 0; i < QuizExcelImportService.TEMPLATE_HEADERS.size(); i++) {
                assertThat(header.getCell(i).getStringCellValue())
                    .isEqualTo(QuizExcelImportService.TEMPLATE_HEADERS.get(i));
            }
        }
    }

    @Test
    void createsUpdatesAndRejectsInvalidOrUnsafeQuizConfigurationChanges() throws Exception {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        AdminPhaseUpsertRequest phaseRequest = new AdminPhaseUpsertRequest(
            "Round 1 Engineering Olympiad",
            "Online individual MCQ round",
            "Read instructions carefully",
            "Asia/Kolkata",
            now.minusHours(1),
            now.plusHours(5),
            PhaseStatus.OPEN,
            true,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null
        );

        mockMvc.perform(
                put("/api/v1/admin/phases/ROUND_1")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(phaseRequest))
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.phaseCode").value("ROUND_1"));

        // Invalid quiz configuration (qualifyingMark > totalMarks)
        AdminQuizCreateRequest invalidQuiz = new AdminQuizCreateRequest(
            null,
            PhaseCode.ROUND_1,
            "Invalid Olympiad",
            null,
            null,
            QuizStatus.DRAFT,
            45,
            now,
            now.plusHours(3),
            new BigDecimal("100.00"),
            new BigDecimal("4.00"),
            new BigDecimal("120.00"),
            false,
            BigDecimal.ZERO,
            1,
            true,
            true,
            true,
            false
        );

        mockMvc.perform(
                post("/api/v1/admin/quizzes")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(invalidQuiz))
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(containsString("exceed total marks")));

        // Valid quiz creation
        AdminQuizCreateRequest validQuiz = new AdminQuizCreateRequest(
            null,
            PhaseCode.ROUND_1,
            "Round 1 Olympiad",
            "Core engineering MCQs",
            "No tab switching",
            QuizStatus.OPEN,
            45,
            now,
            now.plusHours(3),
            new BigDecimal("100.00"),
            new BigDecimal("4.00"),
            new BigDecimal("60.00"),
            false,
            BigDecimal.ZERO,
            1,
            true,
            true,
            true,
            false
        );

        MvcResult createResult = mockMvc.perform(
                post("/api/v1/admin/quizzes")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validQuiz))
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.title").value("Round 1 Olympiad"))
            .andReturn();

        UUID quizId = UUID.fromString(
            objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asText()
        );

        // Simulate existing active participant attempt with stored deadline
        Quiz persistedQuiz = quizRepository.findById(quizId).orElseThrow();
        QuizAttempt attempt = new QuizAttempt();
        attempt.setQuiz(persistedQuiz);
        attempt.setParticipant(participant);
        attempt.setTeam(participant.getTeam());
        attempt.setAttemptNumber(1);
        attempt.setStatus(QuizAttemptStatus.IN_PROGRESS);
        attempt.setStartedAt(now.plusMinutes(5));
        attempt.setDurationMinutesSnapshot(45);
        OffsetDateTime storedDeadline = now.plusMinutes(50);
        attempt.setDeadlineAt(storedDeadline);
        attempt.setMaxPossibleScore(new BigDecimal("100.00"));
        attempt = attemptRepository.saveAndFlush(attempt);

        // Changing duration when attempts exist must return 409 Conflict
        AdminQuizUpdateRequest unsafeDurationChange = new AdminQuizUpdateRequest(
            "Round 1 Olympiad",
            "Updated description",
            "Updated instructions",
            QuizStatus.OPEN,
            60,
            persistedQuiz.getOpenAt(),
            persistedQuiz.getCloseAt(),
            persistedQuiz.getTotalMarks(),
            persistedQuiz.getDefaultMarksPerQuestion(),
            persistedQuiz.getQualifyingMark(),
            false,
            BigDecimal.ZERO,
            1,
            true,
            true,
            true,
            false,
            false
        );

        mockMvc.perform(
                put("/api/v1/admin/quizzes/" + quizId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(unsafeDurationChange))
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message").value(containsString("duration")));

        // Safe update (extending closeAt & updating title) succeeds without mutating active attempt deadline
        AdminQuizUpdateRequest safeUpdate = new AdminQuizUpdateRequest(
            "Round 1 Olympiad (Extended Window)",
            "Updated description",
            "Updated instructions",
            QuizStatus.OPEN,
            45,
            persistedQuiz.getOpenAt(),
            persistedQuiz.getCloseAt().plusHours(1),
            persistedQuiz.getTotalMarks(),
            persistedQuiz.getDefaultMarksPerQuestion(),
            persistedQuiz.getQualifyingMark(),
            false,
            BigDecimal.ZERO,
            1,
            true,
            true,
            true,
            false,
            true
        );

        mockMvc.perform(
                put("/api/v1/admin/quizzes/" + quizId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(safeUpdate))
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.resultsPublished").value(true));

        QuizAttempt reloadedAttempt = attemptRepository.findById(attempt.getId()).orElseThrow();
        assertThat(reloadedAttempt.getDeadlineAt()).isEqualTo(storedDeadline);
        assertThat(reloadedAttempt.getDurationMinutesSnapshot()).isEqualTo(45);
    }

    @Test
    void handlesValidPreviewAtomicConfirmIdempotencyAndQuestionDelete() throws Exception {
        Quiz quiz = createOpenQuiz();
        byte[] workbookBytes = buildWorkbookBytes(
            QuizExcelImportService.TEMPLATE_HEADERS,
            List.of(
                List.of("What is the SI unit of stress?", "Pascal", "Newton", "Joule", "Watt", "A", "4", "0", "Mechanics"),
                List.of("Which cycle models ideal spark ignition?", "Carnot", "Otto", "Diesel", "Rankine", "B", "4", "1", "Thermodynamics")
            )
        );

        MockMultipartFile file = new MockMultipartFile("file", "questions.xlsx", XLSX_MIME, workbookBytes);

        MvcResult previewResult = mockMvc.perform(
                multipart("/api/v1/admin/quizzes/" + quiz.getId() + "/imports/preview")
                    .file(file)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("VALIDATED"))
            .andExpect(jsonPath("$.readyToConfirm").value(true))
            .andExpect(jsonPath("$.totalRows").value(2))
            .andExpect(jsonPath("$.validRows").value(2))
            .andExpect(jsonPath("$.invalidRows").value(0))
            .andExpect(jsonPath("$.previewRows", hasSize(2)))
            .andReturn();

        // Preview MUST NOT insert questions
        assertThat(questionRepository.countByQuizId(quiz.getId())).isZero();

        String importId = objectMapper.readTree(previewResult.getResponse().getContentAsString())
            .get("importId")
            .asText();

        // Confirm atomically inserts 2 questions x 4 options
        mockMvc.perform(
                post("/api/v1/admin/quizzes/" + quiz.getId() + "/imports/" + importId + "/confirm")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("IMPORTED"))
            .andExpect(jsonPath("$.importedCount").value(2))
            .andExpect(jsonPath("$.confirmedByUsername").value("quizmaster"));

        assertThat(questionRepository.countByQuizId(quiz.getId())).isEqualTo(2);

        // Duplicate confirm on same importId is idempotent and inserts zero duplicates
        mockMvc.perform(
                post("/api/v1/admin/quizzes/" + quiz.getId() + "/imports/" + importId + "/confirm")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("IMPORTED"))
            .andExpect(jsonPath("$.importedCount").value(2));

        assertThat(questionRepository.countByQuizId(quiz.getId())).isEqualTo(2);

        // Cross-quiz importId check is rejected (404 Not Found)
        Quiz otherQuiz = createOpenQuiz();
        mockMvc.perform(
                post("/api/v1/admin/quizzes/" + otherQuiz.getId() + "/imports/" + importId + "/confirm")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isNotFound());

        // List questions & delete one
        MvcResult questionsResult = mockMvc.perform(
                get("/api/v1/admin/quizzes/" + quiz.getId() + "/questions")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(2)))
            .andExpect(jsonPath("$[0].options", hasSize(4)))
            .andReturn();

        String firstQuestionId = objectMapper.readTree(questionsResult.getResponse().getContentAsString())
            .get(0)
            .get("id")
            .asText();

        mockMvc.perform(
                delete("/api/v1/admin/quizzes/" + quiz.getId() + "/questions/" + firstQuestionId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isNoContent());

        assertThat(questionRepository.countByQuizId(quiz.getId())).isEqualTo(1);
    }

    @Test
    void validatesInvalidWorkbooksHeadersRowsFileTypeAndSizeAndRollsBackConflictingConfirm() throws Exception {
        Quiz quiz = createOpenQuiz();

        // 1. Invalid file extension (.csv)
        MockMultipartFile csvFile = new MockMultipartFile(
            "file",
            "questions.csv",
            "text/csv",
            "Question,Option A\nQ1,A".getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(
                multipart("/api/v1/admin/quizzes/" + quiz.getId() + "/imports/preview")
                    .file(csvFile)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(containsString(".xlsx")));

        // 2. Spoofed .xlsx magic bytes (corrupt content)
        MockMultipartFile spoofedXlsx = new MockMultipartFile(
            "file",
            "spoofed.xlsx",
            XLSX_MIME,
            "not-a-zip-file".getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(
                multipart("/api/v1/admin/quizzes/" + quiz.getId() + "/imports/preview")
                    .file(spoofedXlsx)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isBadRequest());

        // 3. Oversized file (> 65536 configured test max)
        MockMultipartFile oversized = new MockMultipartFile(
            "file",
            "huge.xlsx",
            XLSX_MIME,
            new byte[70_000]
        );
        mockMvc.perform(
                multipart("/api/v1/admin/quizzes/" + quiz.getId() + "/imports/preview")
                    .file(oversized)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(containsString("maximum allowed size")));

        // 4. Missing header column
        byte[] missingHeaderBytes = buildWorkbookBytes(
            List.of("Question", "Option A", "Option B"),
            List.of(List.of("Q1?", "A", "B"))
        );
        mockMvc.perform(
                multipart("/api/v1/admin/quizzes/" + quiz.getId() + "/imports/preview")
                    .file(new MockMultipartFile("file", "bad_headers.xlsx", XLSX_MIME, missingHeaderBytes))
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.readyToConfirm").value(false))
            .andExpect(jsonPath("$.errors[0].message").value(containsString("Invalid headers")));

        // 5. Row-level validation: invalid correct option, duplicate options, negative/zero marks, duplicate question
        byte[] invalidRowsBytes = buildWorkbookBytes(
            QuizExcelImportService.TEMPLATE_HEADERS,
            List.of(
                List.of("Q1?", "Alpha", "alpha", "Gamma", "Delta", "Z", "0", "-1", "General"),
                List.of("Q2?", "One", "Two", "Three", "Four", "A", "4", "0", "General"),
                List.of("  q2? ", "Five", "Six", "Seven", "Eight", "B", "4", "0", "General")
            )
        );
        MvcResult invalidPreview = mockMvc.perform(
                multipart("/api/v1/admin/quizzes/" + quiz.getId() + "/imports/preview")
                    .file(new MockMultipartFile("file", "bad_rows.xlsx", XLSX_MIME, invalidRowsBytes))
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.validRows").value(1))
            .andExpect(jsonPath("$.invalidRows").value(2))
            .andReturn();

        String failedImportId = objectMapper.readTree(invalidPreview.getResponse().getContentAsString())
            .get("importId")
            .asText();

        // Confirming a failed validation import is blocked (409 Conflict)
        mockMvc.perform(
                post("/api/v1/admin/quizzes/" + quiz.getId() + "/imports/" + failedImportId + "/confirm")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isConflict());
        assertThat(questionRepository.countByQuizId(quiz.getId())).isZero();

        // 6. Transaction rollback: preview 2 valid rows, insert conflicting 2nd question before confirm -> 0 partial inserts
        byte[] rollbackWorkbook = buildWorkbookBytes(
            QuizExcelImportService.TEMPLATE_HEADERS,
            List.of(
                List.of("Unique Q1?", "A1", "B1", "C1", "D1", "A", "4", "0", "Mech"),
                List.of("Colliding Q2?", "A2", "B2", "C2", "D2", "B", "4", "0", "Mech")
            )
        );
        MvcResult validPreview = mockMvc.perform(
                multipart("/api/v1/admin/quizzes/" + quiz.getId() + "/imports/preview")
                    .file(new MockMultipartFile("file", "rollback.xlsx", XLSX_MIME, rollbackWorkbook))
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("VALIDATED"))
            .andReturn();

        String validImportId = objectMapper.readTree(validPreview.getResponse().getContentAsString())
            .get("importId")
            .asText();

        // Simulate concurrent insert of "Colliding Q2?" directly before confirmation
        insertDirectQuestion(quiz, 1, "Colliding Q2?");

        mockMvc.perform(
                post("/api/v1/admin/quizzes/" + quiz.getId() + "/imports/" + validImportId + "/confirm")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message").value(containsString("Duplicate question")));

        // Only the pre-existing question should be present ("Unique Q1?" must have rolled back)
        assertThat(questionRepository.countByQuizId(quiz.getId())).isEqualTo(1);
    }

    @Test
    void deletesUnusedQuizIncludingQuestionsAndImportsWhenNoAttemptsOrResultsExist() throws Exception {
        Quiz quiz = createOpenQuiz();
        byte[] validWorkbook = buildWorkbookBytes(
            QuizExcelImportService.TEMPLATE_HEADERS,
            List.of(
                List.of("What is Youngs modulus unit?", "Pa", "N", "W", "J", "A", "4", "0", "Mechanics")
            )
        );
        MvcResult preview = mockMvc.perform(
                multipart("/api/v1/admin/quizzes/" + quiz.getId() + "/imports/preview")
                    .file(new MockMultipartFile("file", "deletable.xlsx", XLSX_MIME, validWorkbook))
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isOk())
            .andReturn();

        String importId = objectMapper.readTree(preview.getResponse().getContentAsString())
            .get("importId")
            .asText();

        mockMvc.perform(
                post("/api/v1/admin/quizzes/" + quiz.getId() + "/imports/" + importId + "/confirm")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isOk());

        assertThat(questionRepository.countByQuizId(quiz.getId())).isEqualTo(1);
        assertThat(importRepository.findByQuizIdOrderByCreatedAtDesc(quiz.getId())).hasSize(1);

        // Participant token must be rejected
        mockMvc.perform(
                delete("/api/v1/admin/quizzes/" + quiz.getId())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + participantToken)
            )
            .andExpect(status().isForbidden());

        // Safe delete succeeds cleanly for quiz without attempts or team results
        mockMvc.perform(
                delete("/api/v1/admin/quizzes/" + quiz.getId())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isNoContent());

        assertThat(quizRepository.findById(quiz.getId())).isEmpty();
        assertThat(questionRepository.countByQuizId(quiz.getId())).isZero();
        assertThat(importRepository.findByQuizIdOrderByCreatedAtDesc(quiz.getId())).isEmpty();
    }

    @Test
    void rejectsQuizDeletionWhenParticipantAttemptsExistAndPreservesAttemptHistory() throws Exception {
        Quiz quiz = createOpenQuiz();
        insertDirectQuestion(quiz, 1, "Attempted Q1?");

        QuizAttempt attempt = new QuizAttempt();
        attempt.setQuiz(quiz);
        attempt.setParticipant(participant);
        attempt.setTeam(participant.getTeam());
        attempt.setAttemptNumber(1);
        attempt.setStatus(QuizAttemptStatus.SUBMITTED);
        attempt.setStartedAt(OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(10));
        attempt.setDurationMinutesSnapshot(45);
        attempt.setDeadlineAt(OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(35));
        attempt.setSubmittedAt(OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(2));
        attempt.setScore(new BigDecimal("4.00"));
        attempt.setMaxPossibleScore(new BigDecimal("4.00"));
        attempt = attemptRepository.saveAndFlush(attempt);

        mockMvc.perform(
                delete("/api/v1/admin/quizzes/" + quiz.getId())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message").value(containsString("participant attempts")));

        assertThat(quizRepository.findById(quiz.getId())).isPresent();
        assertThat(attemptRepository.findById(attempt.getId())).isPresent();
        assertThat(questionRepository.countByQuizId(quiz.getId())).isEqualTo(1);
    }

    private Quiz createOpenQuiz() {
        CompetitionPhase phase = phaseRepository.findByPhaseCode(PhaseCode.ROUND_1)
            .orElseGet(() -> {
                CompetitionPhase created = new CompetitionPhase();
                created.setPhaseCode(PhaseCode.ROUND_1);
                created.setDisplayOrder(1);
                created.setTitle("Round 1 Olympiad");
                created.setTimezone("Asia/Kolkata");
                created.setStatus(PhaseStatus.OPEN);
                created.setEnabled(true);
                created.setCreatedByAdmin(admin);
                created.setUpdatedByAdmin(admin);
                return phaseRepository.saveAndFlush(created);
            });

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        Quiz quiz = new Quiz();
        quiz.setPhase(phase);
        quiz.setTitle("Engineering Quiz");
        quiz.setStatus(QuizStatus.OPEN);
        quiz.setDurationMinutes(45);
        quiz.setOpenAt(now.minusHours(1));
        quiz.setCloseAt(now.plusHours(4));
        quiz.setTotalMarks(new BigDecimal("100.00"));
        quiz.setDefaultMarksPerQuestion(new BigDecimal("4.00"));
        quiz.setQualifyingMark(new BigDecimal("50.00"));
        quiz.setNegativeMarkingEnabled(true);
        quiz.setDefaultNegativeMarks(new BigDecimal("1.00"));
        quiz.setMaxAttempts(1);
        quiz.setCreatedByAdmin(admin);
        quiz.setUpdatedByAdmin(admin);
        return quizRepository.saveAndFlush(quiz);
    }

    private void insertDirectQuestion(Quiz quiz, int order, String text) {
        QuizQuestion question = new QuizQuestion();
        question.setQuiz(quiz);
        question.setQuestionOrder(order);
        question.setQuestionType(QuestionType.SINGLE_CHOICE);
        question.setQuestionText(text);
        question.setQuestionHash(questionDomainService.computeQuestionHash(text));
        question.setMarks(new BigDecimal("4.00"));
        question.setNegativeMarks(BigDecimal.ZERO);
        for (OptionLabel label : OptionLabel.values()) {
            QuizQuestionOption option = new QuizQuestionOption();
            option.setOptionLabel(label);
            option.setOptionOrder(label.getDefaultOrder());
            option.setOptionText("Direct " + label.name());
            option.setCorrect(label == OptionLabel.A);
            question.addOption(option);
        }
        questionRepository.saveAndFlush(question);
    }

    private byte[] buildWorkbookBytes(List<String> headers, List<List<String>> rows) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Questions");
            Row headerRow = sheet.createRow(0);
            for (int c = 0; c < headers.size(); c++) {
                headerRow.createCell(c).setCellValue(headers.get(c));
            }
            for (int r = 0; r < rows.size(); r++) {
                Row dataRow = sheet.createRow(r + 1);
                List<String> values = rows.get(r);
                for (int c = 0; c < values.size(); c++) {
                    dataRow.createCell(c).setCellValue(values.get(c));
                }
            }
            workbook.write(out);
            return out.toByteArray();
        }
    }
}
