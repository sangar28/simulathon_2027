package com.simulathon.controller;

import com.simulathon.dto.InitiateRound2UploadRequest;
import com.simulathon.dto.InitiateRound2UploadResponse;
import com.simulathon.dto.Round2ParticipantWorkspaceResponse;
import com.simulathon.dto.Round2PolicyDto;
import com.simulathon.dto.SaveRound2DraftRequest;
import com.simulathon.dto.UploadChunkResponse;
import com.simulathon.security.AuthenticatedUser;
import com.simulathon.service.Round2ParticipantSubmissionService;
import com.simulathon.service.Round2ParticipantSubmissionService.AuthorizedDownloadStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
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
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated participant endpoints for Round 2 Engineering Ideation & Design submissions.
 * Read endpoints permit shortlisted team members; write endpoints enforce registered team leader only.
 */
@RestController
@RequestMapping("/api/v1/participant/phases/ROUND_2")
public class ParticipantRound2Controller {

    private final Round2ParticipantSubmissionService submissionService;

    public ParticipantRound2Controller(Round2ParticipantSubmissionService submissionService) {
        this.submissionService = submissionService;
    }

    @GetMapping("/submission")
    public ResponseEntity<Round2ParticipantWorkspaceResponse> getWorkspace(
        @AuthenticationPrincipal AuthenticatedUser participantUser
    ) {
        return ResponseEntity.ok(submissionService.getWorkspace(participantUser));
    }

    @GetMapping("/policy")
    public ResponseEntity<Round2PolicyDto> getPolicy(
        @AuthenticationPrincipal AuthenticatedUser participantUser
    ) {
        return ResponseEntity.ok(submissionService.getPolicyForParticipant(participantUser));
    }

    @PutMapping("/submission/draft")
    public ResponseEntity<Round2ParticipantWorkspaceResponse> saveDraft(
        @Valid @RequestBody SaveRound2DraftRequest request,
        @AuthenticationPrincipal AuthenticatedUser participantUser
    ) {
        return ResponseEntity.ok(submissionService.saveDraft(request, participantUser));
    }

    @PostMapping("/submission/files/initiate")
    public ResponseEntity<InitiateRound2UploadResponse> initiateUpload(
        @Valid @RequestBody InitiateRound2UploadRequest request,
        @AuthenticationPrincipal AuthenticatedUser participantUser
    ) {
        return ResponseEntity.ok(submissionService.initiateUpload(request, participantUser));
    }

    @PutMapping(
        value = "/submission/files/{fileId}/chunk",
        consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE
    )
    public ResponseEntity<UploadChunkResponse> uploadChunk(
        @PathVariable UUID fileId,
        @RequestParam("offset") long offset,
        HttpServletRequest request,
        @AuthenticationPrincipal AuthenticatedUser participantUser
    ) throws IOException {
        return ResponseEntity.ok(
            submissionService.uploadChunk(fileId, offset, request.getInputStream(), participantUser)
        );
    }

    @PostMapping("/submission/files/{fileId}/confirm")
    public ResponseEntity<Round2ParticipantWorkspaceResponse> confirmUpload(
        @PathVariable UUID fileId,
        @AuthenticationPrincipal AuthenticatedUser participantUser
    ) {
        return ResponseEntity.ok(submissionService.confirmUpload(fileId, participantUser));
    }

    @PostMapping("/submission/files/{fileId}/retry")
    public ResponseEntity<InitiateRound2UploadResponse> retryUpload(
        @PathVariable UUID fileId,
        @AuthenticationPrincipal AuthenticatedUser participantUser
    ) {
        return ResponseEntity.ok(submissionService.retryFailedUpload(fileId, participantUser));
    }

    @PostMapping("/submission/files/{fileId}/cancel")
    public ResponseEntity<Round2ParticipantWorkspaceResponse> cancelUpload(
        @PathVariable UUID fileId,
        @AuthenticationPrincipal AuthenticatedUser participantUser
    ) {
        return ResponseEntity.ok(submissionService.cancelPendingOrFailedUpload(fileId, participantUser));
    }

    @DeleteMapping("/submission/files/{fileId}")
    public ResponseEntity<Round2ParticipantWorkspaceResponse> removeFile(
        @PathVariable UUID fileId,
        @AuthenticationPrincipal AuthenticatedUser participantUser
    ) {
        return ResponseEntity.ok(submissionService.removeUploadedFile(fileId, participantUser));
    }

    @PostMapping("/submission/submit")
    public ResponseEntity<Round2ParticipantWorkspaceResponse> finalizeSubmission(
        @Valid @RequestBody(required = false) SaveRound2DraftRequest request,
        @AuthenticationPrincipal AuthenticatedUser participantUser
    ) {
        return ResponseEntity.ok(submissionService.finalizeSubmission(request, participantUser));
    }

    @GetMapping("/submission/files/{fileId}/download")
    public ResponseEntity<InputStreamResource> downloadFile(
        @PathVariable UUID fileId,
        @RequestParam(name = "inline", defaultValue = "false") boolean inline,
        @AuthenticationPrincipal AuthenticatedUser participantUser
    ) {
        AuthorizedDownloadStream stream = submissionService.openParticipantFileStream(fileId, participantUser);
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
}
