package com.simulathon.controller;

import com.simulathon.dto.AdminRound2TeamDetailResponse;
import com.simulathon.dto.AdminRound2TeamListResponse;
import com.simulathon.dto.AdminShortlistDecisionRequest;
import com.simulathon.dto.AdminShortlistDecisionResponse;
import com.simulathon.dto.AdminShortlistHistoryEntryDto;
import com.simulathon.dto.EvaluationCriteriaVersionDto;
import com.simulathon.dto.Round2PolicyDto;
import com.simulathon.dto.SaveEvaluationRequest;
import com.simulathon.dto.SubmissionEvaluationDto;
import com.simulathon.dto.UpdateEvaluationCriteriaRequest;
import com.simulathon.dto.UpdateRound2PolicyRequest;
import com.simulathon.security.AuthenticatedUser;
import com.simulathon.service.AdminTeamMonitoringService.ExportWorkbookResult;
import com.simulathon.service.Round2AdminService;
import com.simulathon.service.Round2AdminService.TeamZipDescriptor;
import com.simulathon.service.Round2ParticipantSubmissionService.AuthorizedDownloadStream;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/**
 * Authenticated admin endpoints for Round 2 upload policy, submission review,
 * Google Drive authorized preview/download/ZIP streaming, versioned evaluation rubrics,
 * manual Round 3 shortlisting, and Round 3 shortlisted team Excel exports.
 */
@RestController
@RequestMapping("/api/v1/admin/round-2")
public class AdminRound2Controller {

    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    );

    private final Round2AdminService round2AdminService;

    public AdminRound2Controller(Round2AdminService round2AdminService) {
        this.round2AdminService = round2AdminService;
    }

    @GetMapping("/policy")
    public ResponseEntity<Round2PolicyDto> getPolicy() {
        return ResponseEntity.ok(round2AdminService.getUploadPolicy());
    }

    @PutMapping("/policy")
    public ResponseEntity<Round2PolicyDto> updatePolicy(
        @Valid @RequestBody UpdateRound2PolicyRequest request,
        @AuthenticationPrincipal AuthenticatedUser adminUser
    ) {
        return ResponseEntity.ok(round2AdminService.updateUploadPolicy(request, adminUser));
    }

    @GetMapping("/criteria")
    public ResponseEntity<EvaluationCriteriaVersionDto> getActiveCriteria() {
        return ResponseEntity.ok(round2AdminService.getActiveCriteria());
    }

    @GetMapping("/criteria/versions")
    public ResponseEntity<List<EvaluationCriteriaVersionDto>> listCriteriaVersions() {
        return ResponseEntity.ok(round2AdminService.listCriteriaVersions());
    }

    @PutMapping("/criteria")
    public ResponseEntity<EvaluationCriteriaVersionDto> updateCriteria(
        @Valid @RequestBody UpdateEvaluationCriteriaRequest request,
        @AuthenticationPrincipal AuthenticatedUser adminUser
    ) {
        return ResponseEntity.ok(round2AdminService.updateCriteria(request, adminUser));
    }

    @GetMapping("/submissions")
    public ResponseEntity<AdminRound2TeamListResponse> listSubmissions(
        @RequestParam(required = false) String search,
        @RequestParam(required = false) String college,
        @RequestParam(required = false) String submissionStatus,
        @RequestParam(required = false) String shortlistStatus,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size
    ) {
        return ResponseEntity.ok(
            round2AdminService.listSubmissions(search, college, submissionStatus, shortlistStatus, page, size)
        );
    }

    @GetMapping("/submissions/teams/{teamId}")
    public ResponseEntity<AdminRound2TeamDetailResponse> getTeamSubmissionDetail(
        @PathVariable UUID teamId
    ) {
        return ResponseEntity.ok(round2AdminService.getTeamSubmissionDetail(teamId));
    }

    @PostMapping("/submissions/teams/{teamId}/evaluate")
    public ResponseEntity<SubmissionEvaluationDto> saveEvaluation(
        @PathVariable UUID teamId,
        @Valid @RequestBody SaveEvaluationRequest request,
        @AuthenticationPrincipal AuthenticatedUser adminUser
    ) {
        return ResponseEntity.ok(round2AdminService.saveEvaluation(teamId, request, adminUser));
    }

    @PostMapping("/submissions/teams/{teamId}/shortlist")
    public ResponseEntity<AdminShortlistDecisionResponse> shortlistTeamForRound3(
        @PathVariable UUID teamId,
        @Valid @RequestBody AdminShortlistDecisionRequest request,
        @AuthenticationPrincipal AuthenticatedUser adminUser
    ) {
        return ResponseEntity.ok(round2AdminService.applyRound2ShortlistDecision(teamId, request, adminUser));
    }

    @GetMapping("/submissions/teams/{teamId}/shortlist-history")
    public ResponseEntity<List<AdminShortlistHistoryEntryDto>> getShortlistHistory(
        @PathVariable UUID teamId
    ) {
        return ResponseEntity.ok(round2AdminService.getRound2ShortlistHistory(teamId));
    }

    @GetMapping("/shortlist-history")
    public ResponseEntity<List<AdminShortlistHistoryEntryDto>> listShortlistHistory() {
        return ResponseEntity.ok(round2AdminService.listAllRound2ShortlistHistory());
    }

    @GetMapping("/submissions/teams/{teamId}/files/{fileId}/download")
    public ResponseEntity<InputStreamResource> downloadFile(
        @PathVariable UUID teamId,
        @PathVariable UUID fileId,
        @RequestParam(name = "inline", defaultValue = "false") boolean inline
    ) {
        AuthorizedDownloadStream stream = round2AdminService.openAdminFileStream(teamId, fileId);
        ContentDisposition disposition = (inline && stream.previewable()
            ? ContentDisposition.inline()
            : ContentDisposition.attachment())
            .filename(stream.filename(), StandardCharsets.UTF_8)
            .build();

        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
            .header("X-Content-Type-Options", "nosniff")
            .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
            .contentType(MediaType.parseMediaType(stream.contentType()))
            .contentLength(stream.contentLength())
            .body(new InputStreamResource(stream.inputStream()));
    }

    @GetMapping("/submissions/teams/{teamId}/files/archive")
    public ResponseEntity<StreamingResponseBody> downloadTeamFilesZip(@PathVariable UUID teamId) {
        TeamZipDescriptor descriptor = round2AdminService.prepareTeamFilesZip(teamId);
        ContentDisposition disposition = ContentDisposition.attachment()
            .filename(descriptor.filename(), StandardCharsets.UTF_8)
            .build();

        StreamingResponseBody body = outputStream -> round2AdminService.streamTeamFilesZip(descriptor.files(), outputStream);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
            .header("X-Content-Type-Options", "nosniff")
            .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
            .contentType(MediaType.parseMediaType("application/zip"))
            .body(body);
    }

    @GetMapping("/shortlisted/export")
    public ResponseEntity<byte[]> exportShortlistedTeams() {
        ExportWorkbookResult result = round2AdminService.exportRound3ShortlistedTeams();
        ContentDisposition disposition = ContentDisposition.attachment()
            .filename(result.filename(), StandardCharsets.UTF_8)
            .build();

        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
            .header("X-Content-Type-Options", "nosniff")
            .contentType(XLSX_MEDIA_TYPE)
            .contentLength(result.workbookBytes().length)
            .body(result.workbookBytes());
    }
}
