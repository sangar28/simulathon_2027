package com.simulathon.controller;

import com.simulathon.dto.AdminQuizCreateRequest;
import com.simulathon.dto.AdminQuizLeaderboardResponse;
import com.simulathon.dto.AdminQuizQuestionResponse;
import com.simulathon.dto.AdminQuizResponse;
import com.simulathon.dto.AdminQuizUpdateRequest;
import com.simulathon.dto.AdminTeamAttemptReviewResponse;
import com.simulathon.dto.QuizImportPreviewResponse;
import com.simulathon.dto.QuizImportSummaryResponse;
import com.simulathon.entity.PhaseCode;
import com.simulathon.security.AuthenticatedUser;
import com.simulathon.service.AdminQuizManagementService;
import com.simulathon.service.AdminRound1MonitoringService;
import com.simulathon.service.QuizExcelImportService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Authenticated admin endpoints for Round 1 quiz configuration, question management,
 * Excel template download, and two-step validated `.xlsx` question paper import.
 */
@RestController
@RequestMapping("/api/v1/admin/quizzes")
public class AdminQuizController {

    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    );

    private final AdminQuizManagementService quizManagementService;
    private final QuizExcelImportService excelImportService;
    private final AdminRound1MonitoringService monitoringService;

    public AdminQuizController(
        AdminQuizManagementService quizManagementService,
        QuizExcelImportService excelImportService,
        AdminRound1MonitoringService monitoringService
    ) {
        this.quizManagementService = quizManagementService;
        this.excelImportService = excelImportService;
        this.monitoringService = monitoringService;
    }

    @PostMapping
    public ResponseEntity<AdminQuizResponse> createQuiz(
        @Valid @RequestBody AdminQuizCreateRequest request,
        @AuthenticationPrincipal AuthenticatedUser adminUser
    ) {
        AdminQuizResponse created = quizManagementService.createQuiz(request, adminUser);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public ResponseEntity<List<AdminQuizResponse>> listQuizzes(
        @RequestParam(required = false) PhaseCode phaseCode
    ) {
        return ResponseEntity.ok(quizManagementService.listQuizzes(phaseCode));
    }

    @GetMapping("/{quizId}")
    public ResponseEntity<AdminQuizResponse> getQuiz(@PathVariable UUID quizId) {
        return ResponseEntity.ok(quizManagementService.getQuiz(quizId));
    }

    @PutMapping("/{quizId}")
    public ResponseEntity<AdminQuizResponse> updateQuiz(
        @PathVariable UUID quizId,
        @Valid @RequestBody AdminQuizUpdateRequest request,
        @AuthenticationPrincipal AuthenticatedUser adminUser
    ) {
        return ResponseEntity.ok(quizManagementService.updateQuiz(quizId, request, adminUser));
    }

    @DeleteMapping("/{quizId}")
    public ResponseEntity<Void> deleteQuiz(
        @PathVariable UUID quizId,
        @AuthenticationPrincipal AuthenticatedUser adminUser
    ) {
        quizManagementService.deleteQuiz(quizId, adminUser);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{quizId}/questions")
    public ResponseEntity<List<AdminQuizQuestionResponse>> listQuestions(@PathVariable UUID quizId) {
        return ResponseEntity.ok(quizManagementService.listQuestions(quizId));
    }

    @DeleteMapping("/{quizId}/questions/{questionId}")
    public ResponseEntity<Void> deleteQuestion(
        @PathVariable UUID quizId,
        @PathVariable UUID questionId,
        @AuthenticationPrincipal AuthenticatedUser adminUser
    ) {
        quizManagementService.deleteQuestion(quizId, questionId, adminUser);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/template")
    public ResponseEntity<byte[]> downloadTemplate() {
        byte[] workbookBytes = excelImportService.generateTemplateWorkbook();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(XLSX_MEDIA_TYPE);
        headers.setContentDisposition(
            ContentDisposition.attachment().filename(QuizExcelImportService.TEMPLATE_FILENAME).build()
        );
        headers.setContentLength(workbookBytes.length);
        return ResponseEntity.ok().headers(headers).body(workbookBytes);
    }

    @PostMapping(value = "/{quizId}/imports/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<QuizImportPreviewResponse> previewImport(
        @PathVariable UUID quizId,
        @RequestPart("file") MultipartFile file,
        @AuthenticationPrincipal AuthenticatedUser adminUser
    ) {
        return ResponseEntity.ok(excelImportService.previewImport(quizId, file, adminUser));
    }

    @PostMapping("/{quizId}/imports/{importId}/confirm")
    public ResponseEntity<QuizImportSummaryResponse> confirmImport(
        @PathVariable UUID quizId,
        @PathVariable UUID importId,
        @AuthenticationPrincipal AuthenticatedUser adminUser
    ) {
        return ResponseEntity.ok(excelImportService.confirmImport(quizId, importId, adminUser));
    }

    @GetMapping("/{quizId}/imports")
    public ResponseEntity<List<QuizImportSummaryResponse>> listImports(@PathVariable UUID quizId) {
        return ResponseEntity.ok(excelImportService.listImports(quizId));
    }

    @GetMapping("/{quizId}/leaderboard")
    public ResponseEntity<AdminQuizLeaderboardResponse> getLeaderboard(
        @PathVariable UUID quizId,
        @RequestParam(required = false) String search,
        @RequestParam(required = false) String college,
        @RequestParam(required = false) String qualificationStatus,
        @RequestParam(required = false) String shortlistDecision,
        @RequestParam(required = false) String sortBy,
        @RequestParam(required = false) String sortDir,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "50") int size
    ) {
        return ResponseEntity.ok(
            monitoringService.getLeaderboard(
                quizId,
                search,
                college,
                qualificationStatus,
                shortlistDecision,
                sortBy,
                sortDir,
                page,
                size
            )
        );
    }

    @GetMapping("/{quizId}/teams/{teamId}/attempts")
    public ResponseEntity<AdminTeamAttemptReviewResponse> getTeamAttemptReview(
        @PathVariable UUID quizId,
        @PathVariable UUID teamId
    ) {
        return ResponseEntity.ok(monitoringService.getTeamAttemptReview(quizId, teamId));
    }
}
