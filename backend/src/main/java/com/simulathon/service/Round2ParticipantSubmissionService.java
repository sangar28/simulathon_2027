package com.simulathon.service;

import com.simulathon.config.Round2Properties;
import com.simulathon.dto.InitiateRound2UploadRequest;
import com.simulathon.dto.InitiateRound2UploadResponse;
import com.simulathon.dto.Round2ParticipantWorkspaceResponse;
import com.simulathon.dto.Round2ParticipantWorkspaceResponse.SubmissionStateDto;
import com.simulathon.dto.Round2PolicyDto;
import com.simulathon.dto.Round2SubmissionFileDto;
import com.simulathon.dto.SaveRound2DraftRequest;
import com.simulathon.dto.UploadChunkResponse;
import com.simulathon.entity.CompetitionPhase;
import com.simulathon.entity.Participant;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.PhaseSubmission;
import com.simulathon.entity.PhaseSubmissionFile;
import com.simulathon.entity.PhaseSubmissionPolicy;
import com.simulathon.entity.PhaseSubmissionStatus;
import com.simulathon.entity.SubmissionFileUploadStatus;
import com.simulathon.entity.Team;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import com.simulathon.entity.TeamPhaseStatus;
import com.simulathon.exception.DriveStorageException;
import com.simulathon.exception.QuizConflictException;
import com.simulathon.exception.QuizDomainException;
import com.simulathon.exception.ResourceNotFoundException;
import com.simulathon.repository.PhaseSubmissionFileRepository;
import com.simulathon.repository.PhaseSubmissionRepository;
import com.simulathon.repository.TeamPhaseStatusRepository;
import com.simulathon.security.AuthenticatedUser;
import com.simulathon.service.GoogleDriveClient.DriveFileMetadata;
import com.simulathon.service.GoogleDriveClient.DriveUploadChunkResult;
import com.simulathon.service.Round2AuthorizationService.AuthorizedRound2Context;
import com.simulathon.service.SubmissionFileValidationService.SanitizedFileDescriptor;
import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Orchestrates Round 2 team-based submissions, chunked Google Drive uploads,
 * concurrency-safe slot counting, leader-only write authorization, and authorized file streaming.
 */
@Service
public class Round2ParticipantSubmissionService {

    private static final Logger log = LoggerFactory.getLogger(Round2ParticipantSubmissionService.class);
    private static final List<SubmissionFileUploadStatus> VISIBLE_FILE_STATUSES = List.of(
        SubmissionFileUploadStatus.PENDING_UPLOAD,
        SubmissionFileUploadStatus.UPLOADING,
        SubmissionFileUploadStatus.UPLOADED,
        SubmissionFileUploadStatus.FAILED
    );
    private static final List<SubmissionFileUploadStatus> IN_PROGRESS_STATUSES = List.of(
        SubmissionFileUploadStatus.PENDING_UPLOAD,
        SubmissionFileUploadStatus.UPLOADING
    );

    private final Round2AuthorizationService authorizationService;
    private final Round2PolicyService policyService;
    private final SubmissionFileValidationService fileValidationService;
    private final Round2UploadRateLimiter rateLimiter;
    private final GoogleDriveClient googleDriveClient;
    private final PhaseSubmissionRepository submissionRepository;
    private final PhaseSubmissionFileRepository fileRepository;
    private final TeamPhaseStatusRepository teamPhaseStatusRepository;
    private final Round2Properties round2Properties;
    private final TransactionTemplate transactionTemplate;
    private final TransactionTemplate requiresNewTransactionTemplate;
    private final Clock utcClock;

    public Round2ParticipantSubmissionService(
        Round2AuthorizationService authorizationService,
        Round2PolicyService policyService,
        SubmissionFileValidationService fileValidationService,
        Round2UploadRateLimiter rateLimiter,
        GoogleDriveClient googleDriveClient,
        PhaseSubmissionRepository submissionRepository,
        PhaseSubmissionFileRepository fileRepository,
        TeamPhaseStatusRepository teamPhaseStatusRepository,
        Round2Properties round2Properties,
        TransactionTemplate transactionTemplate,
        Clock utcClock
    ) {
        this.authorizationService = authorizationService;
        this.policyService = policyService;
        this.fileValidationService = fileValidationService;
        this.rateLimiter = rateLimiter;
        this.googleDriveClient = googleDriveClient;
        this.submissionRepository = submissionRepository;
        this.fileRepository = fileRepository;
        this.teamPhaseStatusRepository = teamPhaseStatusRepository;
        this.round2Properties = round2Properties;
        this.transactionTemplate = transactionTemplate;
        this.requiresNewTransactionTemplate = new TransactionTemplate(transactionTemplate.getTransactionManager());
        this.requiresNewTransactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.utcClock = utcClock;
    }

    @Transactional(readOnly = true)
    public Round2ParticipantWorkspaceResponse getWorkspace(AuthenticatedUser user) {
        AuthorizedRound2Context ctx = authorizationService.authorizeParticipantRead(user);
        PhaseSubmission submission = submissionRepository
            .findByPhaseIdAndTeamId(ctx.round2Phase().getId(), ctx.team().getId())
            .orElse(null);

        return buildWorkspaceResponse(ctx, submission);
    }

    @Transactional(readOnly = true)
    public Round2PolicyDto getPolicyForParticipant(AuthenticatedUser user) {
        AuthorizedRound2Context ctx = authorizationService.authorizeParticipantRead(user);
        return policyService.toDto(ctx.policy());
    }

    @Transactional
    public Round2ParticipantWorkspaceResponse saveDraft(
        SaveRound2DraftRequest request,
        AuthenticatedUser user
    ) {
        AuthorizedRound2Context ctx = authorizationService.authorizeTeamLeaderWrite(user, false, true);
        PhaseSubmission submission = ensureSubmissionLocked(ctx);

        assertSubmissionEditable(submission);

        submission.setTitle(request.title());
        submission.setSummary(request.summary());
        submission.setNotes(request.notes());
        submission.setDeliverableUrl(request.deliverableUrl());
        submission.setLastModifiedByParticipant(ctx.participant());
        if (submission.getSubmittedByParticipant() == null) {
            submission.setSubmittedByParticipant(ctx.participant());
        }
        PhaseSubmission saved = submissionRepository.saveAndFlush(submission);
        markRound2InProgressIfEligible(ctx);

        return buildWorkspaceResponse(ctx, saved);
    }

    public InitiateRound2UploadResponse initiateUpload(
        InitiateRound2UploadRequest request,
        AuthenticatedUser user
    ) {
        AuthorizedRound2Context authCtx = transactionTemplate.execute(status -> {
            AuthorizedRound2Context ctx = authorizationService.authorizeTeamLeaderWrite(user, true, true);
            rateLimiter.checkUploadInitiationAllowed(ctx.team().getId());
            return ctx;
        });
        if (authCtx == null) {
            throw new IllegalStateException("Failed to authorize Round 2 upload initiation");
        }

        final PhaseSubmissionPolicy initialPolicy = authCtx.policy();
        SanitizedFileDescriptor descriptor = fileValidationService.sanitizeAndValidateMetadata(
            request.filename(),
            request.declaredMimeType(),
            request.expectedSizeBytes(),
            initialPolicy
        );

        ensureSubmissionRowExists(authCtx);

        UploadSlotReservation reservation = transactionTemplate.execute(status -> {
            AuthorizedRound2Context ctx = authorizationService.authorizeTeamLeaderWrite(user, true, true);
            PhaseSubmissionPolicy policy = ctx.policy();
            PhaseSubmission submission = submissionRepository
                .findByPhaseIdAndTeamIdForUpdate(ctx.round2Phase().getId(), ctx.team().getId())
                .orElseThrow(() -> new IllegalStateException("Unable to lock Round 2 submission row"));
            assertSubmissionEditable(submission);
            reclaimExpiredPendingUploads(submission.getId(), ctx.serverNow());

            String normalizedIdempotencyKey = trimToNull(request.idempotencyKey());
            if (normalizedIdempotencyKey != null) {
                Optional<PhaseSubmissionFile> existing = fileRepository.findBySubmissionIdAndIdempotencyKey(
                    submission.getId(),
                    normalizedIdempotencyKey
                );
                if (existing.isPresent()) {
                    PhaseSubmissionFile match = existing.get();
                    if (match.getUploadStatus().isInProgress()
                        && Objects.equals(match.getOriginalFilename(), request.filename().trim())
                        && match.getExpectedSizeBytes() == request.expectedSizeBytes()) {
                        long confirmedBytes = safeQueryConfirmedBytes(match);
                        if (confirmedBytes >= 0 && !Objects.equals(match.getUploadedSizeBytes(), confirmedBytes)) {
                            match.setUploadedSizeBytes(confirmedBytes);
                            fileRepository.saveAndFlush(match);
                        }
                        int activeCount = (int) fileRepository.countConsumedSlots(submission.getId());
                        int remaining = Math.max(0, policy.getMaxFilesPerTeam() - activeCount);
                        return new UploadSlotReservation(
                            match.getId(),
                            submission.getId(),
                            submission.getDriveFolderId(),
                            ctx.team().getTeamRegistrationId(),
                            new InitiateRound2UploadResponse(
                                toFileDto(match),
                                round2Properties.getUploadChunkSizeBytes(),
                                confirmedBytes,
                                activeCount,
                                remaining
                            )
                        );
                    }
                }
            }

            PhaseSubmissionFile replacesTarget = null;
            if (request.replacesFileId() != null) {
                if (!policy.isAllowFileReplacement()) {
                    throw new QuizDomainException("File replacement is disabled by the current Round 2 policy");
                }
                replacesTarget = fileRepository.findByIdAndSubmissionId(request.replacesFileId(), submission.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Target file to replace was not found"));
                if (replacesTarget.getUploadStatus() != SubmissionFileUploadStatus.UPLOADED) {
                    throw new QuizDomainException("Only completed uploaded files can be replaced");
                }
                if (fileRepository.existsBySubmissionIdAndReplacesFileIdAndUploadStatusIn(
                    submission.getId(),
                    replacesTarget.getId(),
                    IN_PROGRESS_STATUSES
                )) {
                    throw new QuizConflictException("A replacement upload for this file is already in progress");
                }
            } else {
                long consumedSlots = fileRepository.countConsumedSlots(submission.getId());
                if (consumedSlots >= policy.getMaxFilesPerTeam()) {
                    throw new QuizDomainException(
                        "Maximum allowed file count (" + policy.getMaxFilesPerTeam()
                            + ") reached for this team submission. Remove or replace an existing file before uploading another."
                    );
                }
            }

            PhaseSubmissionFile fileRecord = new PhaseSubmissionFile();
            fileRecord.setSubmission(submission);
            fileRecord.setUploadedByParticipant(ctx.participant());
            fileRecord.setOriginalFilename(request.filename().trim());
            fileRecord.setSanitizedFilename(descriptor.sanitizedFilename());
            fileRecord.setFileExtension(descriptor.extension());
            fileRecord.setDeclaredMimeType(descriptor.declaredMimeType());
            fileRecord.setExpectedSizeBytes(request.expectedSizeBytes());
            fileRecord.setUploadedSizeBytes(0L);
            fileRecord.setSha256Checksum(normalizeSha256(request.sha256Checksum()));
            fileRecord.setUploadStatus(SubmissionFileUploadStatus.PENDING_UPLOAD);
            fileRecord.setReplacesFile(replacesTarget);
            fileRecord.setIdempotencyKey(normalizedIdempotencyKey);
            fileRecord.setUploadInitializedAt(ctx.serverNow());

            PhaseSubmissionFile savedFile = fileRepository.saveAndFlush(fileRecord);
            submission.setLastModifiedByParticipant(ctx.participant());
            submissionRepository.saveAndFlush(submission);
            markRound2InProgressIfEligible(ctx);

            return new UploadSlotReservation(
                savedFile.getId(),
                submission.getId(),
                submission.getDriveFolderId(),
                ctx.team().getTeamRegistrationId(),
                null
            );
        });

        if (reservation == null) {
            throw new IllegalStateException("Failed to reserve upload slot");
        }
        if (reservation.idempotentResponse() != null) {
            return reservation.idempotentResponse();
        }

        final String teamFolderId;
        final String sessionUri;
        try {
            teamFolderId = reservation.existingFolderId() != null && !reservation.existingFolderId().isBlank()
                ? reservation.existingFolderId()
                : googleDriveClient.ensureTeamFolder(reservation.teamRegistrationId());
            sessionUri = googleDriveClient.initiateResumableUpload(
                teamFolderId,
                descriptor.sanitizedFilename(),
                descriptor.declaredMimeType(),
                request.expectedSizeBytes()
            );
        } catch (RuntimeException ex) {
            markFileFailed(reservation.fileId(), ex.getMessage());
            throw ex;
        }

        return transactionTemplate.execute(status -> {
            PhaseSubmission submission = submissionRepository.findById(reservation.submissionId())
                .orElseThrow(() -> new ResourceNotFoundException("Round 2 submission not found"));
            if (submission.getDriveFolderId() == null || submission.getDriveFolderId().isBlank()) {
                submission.setDriveFolderId(teamFolderId);
                submissionRepository.saveAndFlush(submission);
            }
            PhaseSubmissionFile file = fileRepository.findById(reservation.fileId())
                .orElseThrow(() -> new ResourceNotFoundException("Upload file record not found"));
            file.setDriveParentFolderId(teamFolderId);
            file.setDriveResumableSessionUri(sessionUri);
            PhaseSubmissionFile saved = fileRepository.saveAndFlush(file);

            int activeCount = (int) fileRepository.countConsumedSlots(submission.getId());
            PhaseSubmissionPolicy currentPolicy = policyService.getPolicyOrThrow(submission.getPhase());
            int remaining = Math.max(0, currentPolicy.getMaxFilesPerTeam() - activeCount);
            return new InitiateRound2UploadResponse(
                toFileDto(saved),
                round2Properties.getUploadChunkSizeBytes(),
                0L,
                activeCount,
                remaining
            );
        });
    }

    public UploadChunkResponse uploadChunk(
        UUID fileId,
        long offset,
        InputStream chunkStream,
        AuthenticatedUser user
    ) {
        if (offset < 0) {
            throw new QuizDomainException("Chunk offset cannot be negative");
        }

        // Pre-validate ownership, state, and read bounded chunk outside long Drive HTTP transfer
        ChunkPrepContext prep = transactionTemplate.execute(status -> {
            AuthorizedRound2Context ctx = authorizationService.authorizeTeamLeaderWrite(user, true, true);
            PhaseSubmission submission = submissionRepository
                .findByPhaseIdAndTeamId(ctx.round2Phase().getId(), ctx.team().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Round 2 submission not found"));
            assertSubmissionEditable(submission);

            PhaseSubmissionFile file = fileRepository.findByIdAndSubmissionId(fileId, submission.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Upload file record not found"));

            if (!file.getUploadStatus().isInProgress()) {
                throw new QuizConflictException("File upload is not active (current status: " + file.getUploadStatus() + ")");
            }
            if (file.getDriveResumableSessionUri() == null || file.getDriveResumableSessionUri().isBlank()) {
                throw new QuizDomainException("Upload session URL is missing. Please retry initiating the upload.");
            }
            if (offset >= file.getExpectedSizeBytes()) {
                throw new QuizDomainException("Chunk offset exceeds expected file size");
            }
            long expectedOffset = file.getUploadedSizeBytes() != null ? file.getUploadedSizeBytes() : 0L;
            if (offset != expectedOffset) {
                throw new QuizConflictException(
                    "Invalid chunk offset " + offset + ". Expected sequential byte offset " + expectedOffset + "."
                );
            }
            if (file.getExpectedSizeBytes() > ctx.policy().getMaxFileSizeBytes()) {
                throw new QuizDomainException("File exceeds current maximum allowed file size");
            }
            return new ChunkPrepContext(file, ctx.policy());
        });

        if (prep == null) {
            throw new IllegalStateException("Failed to prepare upload chunk context");
        }

        int maxAllowedChunk = Math.max(round2Properties.getUploadChunkSizeBytes(), 262_144);
        long remainingExpected = prep.file().getExpectedSizeBytes() - offset;
        int maxReadForChunk = (int) Math.min(maxAllowedChunk, remainingExpected);
        byte[] buffer = readBoundedChunk(chunkStream, maxReadForChunk + 1);
        int chunkLen = buffer.length;

        if (chunkLen == 0) {
            throw new QuizDomainException("Chunk payload cannot be empty");
        }
        if (chunkLen > maxAllowedChunk || offset + chunkLen > prep.file().getExpectedSizeBytes()) {
            throw new QuizDomainException(
                "Uploaded chunk size exceeds expected remaining bytes or chunk limit"
            );
        }

        String detectedMime = null;
        if (offset == 0) {
            try {
                detectedMime = fileValidationService.inspectFirstChunkSignature(
                    prep.file().getFileExtension(),
                    prep.file().getDeclaredMimeType(),
                    buffer,
                    chunkLen,
                    prep.file().getExpectedSizeBytes(),
                    prep.policy()
                );
            } catch (RuntimeException ex) {
                markFileFailed(fileId, ex.getMessage());
                throw ex;
            }
        }

        DriveUploadChunkResult driveResult;
        try {
            driveResult = googleDriveClient.uploadChunk(
                prep.file().getDriveResumableSessionUri(),
                buffer,
                chunkLen,
                offset,
                prep.file().getExpectedSizeBytes()
            );
        } catch (DriveStorageException ex) {
            if (!ex.isRetryable()) {
                markFileFailed(fileId, ex.getMessage());
            }
            throw ex;
        }

        final String resolvedDetectedMime = detectedMime;
        return transactionTemplate.execute(status -> {
            PhaseSubmissionFile entity = fileRepository.findById(fileId)
                .orElseThrow(() -> new ResourceNotFoundException("Upload file record not found"));
            if (resolvedDetectedMime != null) {
                entity.setDetectedMimeType(resolvedDetectedMime);
            }
            entity.setUploadStatus(SubmissionFileUploadStatus.UPLOADING);
            entity.setUploadedSizeBytes(driveResult.confirmedBytes());
            entity.setFailureReason(null);
            if (driveResult.completed() && driveResult.fileMetadata() != null) {
                entity.setDriveFileId(driveResult.fileMetadata().id());
                entity.setDriveMd5Checksum(driveResult.fileMetadata().md5Checksum());
                entity.setDriveOwnerEmail(driveResult.fileMetadata().ownerEmail());
            }
            PhaseSubmissionFile saved = fileRepository.saveAndFlush(entity);
            return new UploadChunkResponse(
                toFileDto(saved),
                driveResult.confirmedBytes(),
                driveResult.completed(),
                round2Properties.getUploadChunkSizeBytes()
            );
        });
    }

    public Round2ParticipantWorkspaceResponse confirmUpload(UUID fileId, AuthenticatedUser user) {
        ConfirmPrepContext prep = transactionTemplate.execute(status -> {
            AuthorizedRound2Context ctx = authorizationService.authorizeTeamLeaderWrite(user, false, true);
            PhaseSubmission submission = ensureSubmissionLocked(ctx);
            assertSubmissionEditable(submission);

            PhaseSubmissionFile file = fileRepository.findByIdAndSubmissionId(fileId, submission.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Upload file record not found"));

            if (file.getUploadStatus() == SubmissionFileUploadStatus.UPLOADED) {
                return ConfirmPrepContext.alreadyUploaded(buildWorkspaceResponse(ctx, submission));
            }
            if (!file.getUploadStatus().isInProgress()) {
                throw new QuizConflictException(
                    "Cannot confirm upload in status " + file.getUploadStatus()
                );
            }
            return new ConfirmPrepContext(
                null,
                file.getId(),
                submission.getId(),
                submission.getDriveFolderId(),
                file.getDriveFileId(),
                file.getDriveResumableSessionUri(),
                file.getExpectedSizeBytes(),
                file.getDetectedMimeType(),
                ctx.policy().getMaxFileSizeBytes()
            );
        });

        if (prep == null) {
            throw new IllegalStateException("Failed to prepare upload confirmation context");
        }
        if (prep.alreadyConfirmedWorkspace() != null) {
            return prep.alreadyConfirmedWorkspace();
        }

        final DriveFileMetadata verifiedMetadata;
        if (prep.driveFileId() != null && !prep.driveFileId().isBlank()) {
            try {
                verifiedMetadata = googleDriveClient.getFileMetadata(prep.driveFileId());
            } catch (DriveStorageException ex) {
                if (!ex.isRetryable()) {
                    failUploadAndTrashDrive(prep.fileId(), prep.driveFileId(), ex.getMessage());
                }
                throw ex;
            }
        } else if (prep.driveResumableSessionUri() != null && !prep.driveResumableSessionUri().isBlank()) {
            final DriveUploadChunkResult progress;
            try {
                progress = googleDriveClient.queryUploadProgress(
                    prep.driveResumableSessionUri(),
                    prep.expectedSizeBytes()
                );
            } catch (DriveStorageException ex) {
                if (!ex.isRetryable()) {
                    failUploadAndTrashDrive(prep.fileId(), null, ex.getMessage());
                }
                throw ex;
            }
            if (!progress.completed() || progress.fileMetadata() == null) {
                throw new QuizDomainException(
                    "File upload to Google Drive is incomplete (" + progress.confirmedBytes()
                        + " / " + prep.expectedSizeBytes() + " bytes received)."
                );
            }
            verifiedMetadata = progress.fileMetadata();
        } else {
            String missingSessionMsg = "No active Drive upload session exists for this file";
            failUploadAndTrashDrive(prep.fileId(), null, missingSessionMsg);
            throw new QuizDomainException(missingSessionMsg);
        }

        if (verifiedMetadata == null) {
            throw new DriveStorageException(
                "Google Drive did not return metadata for the uploaded file",
                HttpStatus.BAD_GATEWAY,
                true
            );
        }

        String candidateDriveFileId = verifiedMetadata.id() != null && !verifiedMetadata.id().isBlank()
            ? verifiedMetadata.id()
            : prep.driveFileId();

        if (verifiedMetadata.trashed()) {
            String trashedMsg = "Uploaded Drive file is marked trashed";
            failUploadAndTrashDrive(prep.fileId(), null, trashedMsg);
            throw new DriveStorageException(trashedMsg, HttpStatus.BAD_GATEWAY, false);
        }
        if (verifiedMetadata.sizeBytes() != null && !Objects.equals(verifiedMetadata.sizeBytes(), prep.expectedSizeBytes())) {
            String sizeMismatchMsg = "Uploaded file size mismatch: expected " + prep.expectedSizeBytes()
                + " bytes, but Drive recorded " + verifiedMetadata.sizeBytes() + " bytes.";
            failUploadAndTrashDrive(prep.fileId(), candidateDriveFileId, sizeMismatchMsg);
            throw new QuizDomainException(sizeMismatchMsg);
        }
        if (verifiedMetadata.sizeBytes() != null && verifiedMetadata.sizeBytes() > prep.maxFileSizeBytes()) {
            String maxSizeMsg = "Uploaded file exceeds maximum policy size";
            failUploadAndTrashDrive(prep.fileId(), candidateDriveFileId, maxSizeMsg);
            throw new QuizDomainException(maxSizeMsg);
        }
        if (prep.submissionDriveFolderId() != null
            && verifiedMetadata.parents() != null
            && !verifiedMetadata.parents().isEmpty()
            && !verifiedMetadata.parents().contains(prep.submissionDriveFolderId())) {
            String parentMsg = "Drive parent folder verification failed for uploaded file";
            failUploadAndTrashDrive(prep.fileId(), candidateDriveFileId, parentMsg);
            throw new DriveStorageException(parentMsg, HttpStatus.BAD_GATEWAY, false);
        }
        if (prep.detectedMimeType() == null || prep.detectedMimeType().isBlank()) {
            String signatureMsg = "File signature was not verified during chunk upload. Please re-upload the file.";
            failUploadAndTrashDrive(prep.fileId(), candidateDriveFileId, signatureMsg);
            throw new QuizDomainException(signatureMsg);
        }

        return transactionTemplate.execute(status -> {
            AuthorizedRound2Context ctx = authorizationService.authorizeTeamLeaderWrite(user, false, true);
            PhaseSubmission submission = ensureSubmissionLocked(ctx);
            assertSubmissionEditable(submission);

            PhaseSubmissionFile file = fileRepository.findByIdAndSubmissionId(fileId, submission.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Upload file record not found"));

            if (file.getUploadStatus() == SubmissionFileUploadStatus.UPLOADED) {
                return buildWorkspaceResponse(ctx, submission);
            }
            if (!file.getUploadStatus().isInProgress()) {
                throw new QuizConflictException(
                    "Cannot confirm upload in status " + file.getUploadStatus()
                );
            }
            if (file.getDetectedMimeType() == null || file.getDetectedMimeType().isBlank()) {
                throw new QuizDomainException(
                    "File signature was not verified during chunk upload. Please re-upload the file."
                );
            }

            file.setDriveFileId(verifiedMetadata.id());
            file.setDriveMd5Checksum(verifiedMetadata.md5Checksum());
            file.setDriveOwnerEmail(verifiedMetadata.ownerEmail());
            file.setUploadedSizeBytes(
                verifiedMetadata.sizeBytes() != null ? verifiedMetadata.sizeBytes() : file.getExpectedSizeBytes()
            );
            file.setUploadStatus(SubmissionFileUploadStatus.UPLOADED);
            file.setUploadedAt(ctx.serverNow());
            file.setDriveResumableSessionUri(null);
            file.setFailureReason(null);

            PhaseSubmissionFile confirmedFile = fileRepository.saveAndFlush(file);

            PhaseSubmissionFile replacedTarget = confirmedFile.getReplacesFile();
            if (replacedTarget != null && replacedTarget.getUploadStatus() == SubmissionFileUploadStatus.UPLOADED) {
                replacedTarget.setUploadStatus(SubmissionFileUploadStatus.REPLACED);
                replacedTarget.setReplacedByFile(confirmedFile);
                replacedTarget.setDeletedAt(ctx.serverNow());
                replacedTarget.setDeletedByParticipant(ctx.participant());
                fileRepository.saveAndFlush(replacedTarget);
                scheduleDriveTrashAfterCommit(replacedTarget.getDriveFileId());
            }

            syncLegacySubmissionFileFields(submission);
            submission.setLastModifiedByParticipant(ctx.participant());
            PhaseSubmission savedSubmission = submissionRepository.saveAndFlush(submission);
            markRound2InProgressIfEligible(ctx);

            log.info(
                "Team {} leader confirmed Round 2 file {} ({} bytes)",
                ctx.team().getTeamRegistrationId(),
                confirmedFile.getId(),
                confirmedFile.getUploadedSizeBytes()
            );
            return buildWorkspaceResponse(ctx, savedSubmission);
        });
    }

    @Transactional
    public InitiateRound2UploadResponse retryFailedUpload(UUID fileId, AuthenticatedUser user) {
        AuthorizedRound2Context ctx = authorizationService.authorizeTeamLeaderWrite(user, true, true);
        rateLimiter.checkUploadInitiationAllowed(ctx.team().getId());

        PhaseSubmission submission = ensureSubmissionLocked(ctx);
        assertSubmissionEditable(submission);
        reclaimExpiredPendingUploads(submission.getId(), ctx.serverNow());

        PhaseSubmissionFile file = fileRepository.findByIdAndSubmissionId(fileId, submission.getId())
            .orElseThrow(() -> new ResourceNotFoundException("File record not found"));

        if (file.getUploadStatus() == SubmissionFileUploadStatus.PENDING_UPLOAD
            || file.getUploadStatus() == SubmissionFileUploadStatus.UPLOADING) {
            long confirmedBytes = safeQueryConfirmedBytes(file);
            if (confirmedBytes >= 0) {
                if (!Objects.equals(file.getUploadedSizeBytes(), confirmedBytes)) {
                    file.setUploadedSizeBytes(confirmedBytes);
                    fileRepository.saveAndFlush(file);
                }
                int activeCount = (int) fileRepository.countConsumedSlots(submission.getId());
                int remaining = Math.max(0, ctx.policy().getMaxFilesPerTeam() - activeCount);
                return new InitiateRound2UploadResponse(
                    toFileDto(file),
                    round2Properties.getUploadChunkSizeBytes(),
                    confirmedBytes,
                    activeCount,
                    remaining
                );
            }
        } else if (file.getUploadStatus() != SubmissionFileUploadStatus.FAILED) {
            throw new QuizConflictException(
                "Only failed or interrupted uploads can be retried (current status: " + file.getUploadStatus() + ")"
            );
        }

        fileValidationService.sanitizeAndValidateMetadata(
            file.getSanitizedFilename(),
            file.getDeclaredMimeType(),
            file.getExpectedSizeBytes(),
            ctx.policy()
        );

        if (file.getReplacesFile() == null) {
            long consumedSlots = fileRepository.countConsumedSlots(submission.getId());
            if (consumedSlots >= ctx.policy().getMaxFilesPerTeam()) {
                throw new QuizDomainException(
                    "Maximum allowed file count (" + ctx.policy().getMaxFilesPerTeam() + ") reached"
                );
            }
        }

        String teamFolderId = submission.getDriveFolderId();
        if (teamFolderId == null || teamFolderId.isBlank()) {
            teamFolderId = googleDriveClient.ensureTeamFolder(ctx.team().getTeamRegistrationId());
            submission.setDriveFolderId(teamFolderId);
            submissionRepository.saveAndFlush(submission);
        }

        String newSessionUri = googleDriveClient.initiateResumableUpload(
            teamFolderId,
            file.getSanitizedFilename(),
            file.getDeclaredMimeType(),
            file.getExpectedSizeBytes()
        );

        file.setUploadStatus(SubmissionFileUploadStatus.PENDING_UPLOAD);
        file.setDriveFileId(null);
        file.setDriveMd5Checksum(null);
        file.setDriveOwnerEmail(null);
        file.setDetectedMimeType(null);
        file.setDriveParentFolderId(teamFolderId);
        file.setDriveResumableSessionUri(newSessionUri);
        file.setUploadedSizeBytes(0L);
        file.setFailureReason(null);
        file.setUploadInitializedAt(ctx.serverNow());

        PhaseSubmissionFile saved = fileRepository.saveAndFlush(file);
        int activeCount = (int) fileRepository.countConsumedSlots(submission.getId());
        int remaining = Math.max(0, ctx.policy().getMaxFilesPerTeam() - activeCount);

        return new InitiateRound2UploadResponse(
            toFileDto(saved),
            round2Properties.getUploadChunkSizeBytes(),
            0L,
            activeCount,
            remaining
        );
    }

    @Transactional
    public Round2ParticipantWorkspaceResponse cancelPendingOrFailedUpload(UUID fileId, AuthenticatedUser user) {
        AuthorizedRound2Context ctx = authorizationService.authorizeTeamLeaderWrite(user, false, true);
        PhaseSubmission submission = ensureSubmissionLocked(ctx);
        assertSubmissionEditable(submission);

        PhaseSubmissionFile file = fileRepository.findByIdAndSubmissionId(fileId, submission.getId())
            .orElseThrow(() -> new ResourceNotFoundException("File record not found"));

        if (file.getUploadStatus() == SubmissionFileUploadStatus.UPLOADED) {
            throw new QuizConflictException("Use file removal endpoint for already uploaded files");
        }
        if (file.getUploadStatus() == SubmissionFileUploadStatus.CANCELLED
            || file.getUploadStatus() == SubmissionFileUploadStatus.DELETED) {
            return buildWorkspaceResponse(ctx, submission);
        }

        String orphanDriveFileId = file.getDriveFileId();
        file.setUploadStatus(SubmissionFileUploadStatus.CANCELLED);
        file.setDriveResumableSessionUri(null);
        file.setDriveFileId(null);
        file.setDeletedAt(ctx.serverNow());
        file.setDeletedByParticipant(ctx.participant());
        fileRepository.saveAndFlush(file);

        scheduleDriveTrashAfterCommit(orphanDriveFileId);
        return buildWorkspaceResponse(ctx, submission);
    }

    @Transactional
    public Round2ParticipantWorkspaceResponse removeUploadedFile(UUID fileId, AuthenticatedUser user) {
        AuthorizedRound2Context ctx = authorizationService.authorizeTeamLeaderWrite(user, false, true);
        if (!ctx.policy().isAllowFileRemoval()) {
            throw new QuizDomainException("File removal is disabled by the current Round 2 upload policy");
        }

        PhaseSubmission submission = ensureSubmissionLocked(ctx);
        assertSubmissionEditable(submission);

        PhaseSubmissionFile file = fileRepository.findByIdAndSubmissionId(fileId, submission.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Uploaded file not found"));

        if (file.getUploadStatus() == SubmissionFileUploadStatus.DELETED) {
            return buildWorkspaceResponse(ctx, submission);
        }
        if (file.getUploadStatus() != SubmissionFileUploadStatus.UPLOADED) {
            throw new QuizConflictException("Only completed uploaded files can be removed");
        }
        if (fileRepository.existsBySubmissionIdAndReplacesFileIdAndUploadStatusIn(
            submission.getId(),
            file.getId(),
            IN_PROGRESS_STATUSES
        )) {
            throw new QuizConflictException("Cancel the in-progress replacement upload before removing this file");
        }

        file.setUploadStatus(SubmissionFileUploadStatus.DELETED);
        file.setDeletedAt(ctx.serverNow());
        file.setDeletedByParticipant(ctx.participant());
        fileRepository.saveAndFlush(file);

        syncLegacySubmissionFileFields(submission);
        submission.setLastModifiedByParticipant(ctx.participant());
        PhaseSubmission saved = submissionRepository.saveAndFlush(submission);

        scheduleDriveTrashAfterCommit(file.getDriveFileId());
        return buildWorkspaceResponse(ctx, saved);
    }

    @Transactional
    public Round2ParticipantWorkspaceResponse finalizeSubmission(
        SaveRound2DraftRequest optionalDraftUpdate,
        AuthenticatedUser user
    ) {
        AuthorizedRound2Context ctx = authorizationService.authorizeTeamLeaderWrite(user, false, true);
        PhaseSubmission submission = ensureSubmissionLocked(ctx);
        assertSubmissionEditable(submission);
        reclaimExpiredPendingUploads(submission.getId(), ctx.serverNow());

        if (optionalDraftUpdate != null) {
            submission.setTitle(optionalDraftUpdate.title());
            submission.setSummary(optionalDraftUpdate.summary());
            submission.setNotes(optionalDraftUpdate.notes());
            submission.setDeliverableUrl(optionalDraftUpdate.deliverableUrl());
        }

        if (submission.getTitle() == null || submission.getTitle().isBlank()) {
            throw new QuizDomainException("Submission title is required before final submission");
        }

        List<PhaseSubmissionFile> inProgress = fileRepository.findBySubmissionIdAndUploadStatusInOrderByCreatedAtAsc(
            submission.getId(),
            IN_PROGRESS_STATUSES
        );
        if (!inProgress.isEmpty()) {
            throw new QuizConflictException(
                "Please wait for or cancel all in-progress uploads before finalizing your Round 2 submission"
            );
        }

        List<PhaseSubmissionFile> uploadedFiles = fileRepository.findBySubmissionIdAndUploadStatusInOrderByCreatedAtAsc(
            submission.getId(),
            List.of(SubmissionFileUploadStatus.UPLOADED)
        );
        if (uploadedFiles.isEmpty()) {
            throw new QuizDomainException(
                "Upload at least one engineering submission file before finalizing your Round 2 submission"
            );
        }

        syncLegacySubmissionFileFields(submission);
        submission.setStatus(PhaseSubmissionStatus.SUBMITTED);
        submission.setSubmittedAt(ctx.serverNow());
        submission.setSubmittedByParticipant(ctx.participant());
        submission.setLastModifiedByParticipant(ctx.participant());
        PhaseSubmission saved = submissionRepository.saveAndFlush(submission);

        TeamPhaseStatus round2Status = teamPhaseStatusRepository
            .findByTeamIdAndPhaseId(ctx.team().getId(), ctx.round2Phase().getId())
            .orElseThrow(() -> new QuizDomainException("Team Round 2 status record is missing"));
        if (round2Status.getEligibilityStatus() == TeamPhaseEligibilityStatus.ELIGIBLE
            || round2Status.getEligibilityStatus() == TeamPhaseEligibilityStatus.IN_PROGRESS) {
            round2Status.setEligibilityStatus(TeamPhaseEligibilityStatus.SUBMITTED);
            teamPhaseStatusRepository.saveAndFlush(round2Status);
        }

        log.info(
            "Team {} leader finalized Round 2 submission {} with {} file(s)",
            ctx.team().getTeamRegistrationId(),
            saved.getId(),
            uploadedFiles.size()
        );
        return buildWorkspaceResponse(ctx, saved);
    }

    @Transactional(readOnly = true)
    public AuthorizedDownloadStream openParticipantFileStream(UUID fileId, AuthenticatedUser user) {
        AuthorizedRound2Context ctx = authorizationService.authorizeParticipantRead(user);
        PhaseSubmission submission = submissionRepository
            .findByPhaseIdAndTeamId(ctx.round2Phase().getId(), ctx.team().getId())
            .orElseThrow(() -> new ResourceNotFoundException("Round 2 submission not found"));

        PhaseSubmissionFile file = fileRepository.findByIdAndSubmissionId(fileId, submission.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Uploaded file not found"));

        if (file.getUploadStatus() != SubmissionFileUploadStatus.UPLOADED || file.getDriveFileId() == null) {
            throw new QuizDomainException("File is not available for download");
        }

        InputStream stream = googleDriveClient.openDownloadStream(file.getDriveFileId());
        String contentType = file.getDetectedMimeType() != null && !file.getDetectedMimeType().isBlank()
            ? file.getDetectedMimeType()
            : "application/octet-stream";
        boolean previewable = fileValidationService.isPreviewable(file.getFileExtension(), contentType);

        return new AuthorizedDownloadStream(
            file.getSanitizedFilename(),
            contentType,
            file.getUploadedSizeBytes() != null ? file.getUploadedSizeBytes() : file.getExpectedSizeBytes(),
            previewable,
            stream
        );
    }

    private void ensureSubmissionRowExists(AuthorizedRound2Context ctx) {
        UUID phaseId = ctx.round2Phase().getId();
        UUID teamId = ctx.team().getId();
        try {
            transactionTemplate.executeWithoutResult(status -> {
                if (submissionRepository.findByPhaseIdAndTeamId(phaseId, teamId).isEmpty()) {
                    PhaseSubmission draft = new PhaseSubmission();
                    draft.setPhase(ctx.round2Phase());
                    draft.setTeam(ctx.team());
                    draft.setSubmittedByParticipant(ctx.participant());
                    draft.setLastModifiedByParticipant(ctx.participant());
                    draft.setTitle("Round 2 Submission — " + ctx.team().getTeamRegistrationId());
                    draft.setStatus(PhaseSubmissionStatus.DRAFT);
                    submissionRepository.saveAndFlush(draft);
                }
            });
        } catch (DataIntegrityViolationException ignored) {
            // Concurrent request inserted the row first; subsequent lock step finds it.
        }
    }

    private PhaseSubmission ensureSubmissionLocked(AuthorizedRound2Context ctx) {
        UUID phaseId = ctx.round2Phase().getId();
        UUID teamId = ctx.team().getId();
        Optional<PhaseSubmission> locked = submissionRepository.findByPhaseIdAndTeamIdForUpdate(phaseId, teamId);
        if (locked.isPresent()) {
            return locked.get();
        }

        try {
            requiresNewTransactionTemplate.executeWithoutResult(status -> {
                if (submissionRepository.findByPhaseIdAndTeamId(phaseId, teamId).isEmpty()) {
                    PhaseSubmission draft = new PhaseSubmission();
                    draft.setPhase(ctx.round2Phase());
                    draft.setTeam(ctx.team());
                    draft.setSubmittedByParticipant(ctx.participant());
                    draft.setLastModifiedByParticipant(ctx.participant());
                    draft.setTitle("Round 2 Submission — " + ctx.team().getTeamRegistrationId());
                    draft.setStatus(PhaseSubmissionStatus.DRAFT);
                    submissionRepository.saveAndFlush(draft);
                }
            });
        } catch (DataIntegrityViolationException ignored) {
            // Concurrent transaction inserted the submission row first; re-acquire lock below.
        }

        return submissionRepository.findByPhaseIdAndTeamIdForUpdate(phaseId, teamId)
            .orElseThrow(() -> new IllegalStateException("Unable to lock Round 2 submission row"));
    }

    private void reclaimExpiredPendingUploads(UUID submissionId, OffsetDateTime serverNow) {
        OffsetDateTime cutoff = serverNow.minusMinutes(round2Properties.getPendingSessionExpiryMinutes());
        List<PhaseSubmissionFile> inProgress = fileRepository.findBySubmissionIdAndUploadStatusInOrderByCreatedAtAsc(
            submissionId,
            IN_PROGRESS_STATUSES
        );
        for (PhaseSubmissionFile pending : inProgress) {
            OffsetDateTime activityTime = pending.getUpdatedAt() != null
                ? pending.getUpdatedAt()
                : pending.getUploadInitializedAt();
            if (activityTime != null && activityTime.isBefore(cutoff)) {
                String orphanDriveFileId = pending.getDriveFileId();
                pending.setUploadStatus(SubmissionFileUploadStatus.FAILED);
                pending.setDriveResumableSessionUri(null);
                pending.setDriveFileId(null);
                pending.setFailureReason("Upload session expired before confirmation. Retry or cancel to free slot.");
                fileRepository.saveAndFlush(pending);
                scheduleDriveTrashAfterCommit(orphanDriveFileId);
            }
        }
    }

    private void markFileFailed(UUID fileId, String reason) {
        String orphanDriveFileId = transactionTemplate.execute(status ->
            fileRepository.findById(fileId).map(entity -> {
                if (entity.getUploadStatus().isInProgress()) {
                    String driveId = entity.getDriveFileId();
                    entity.setUploadStatus(SubmissionFileUploadStatus.FAILED);
                    entity.setDriveResumableSessionUri(null);
                    entity.setDriveFileId(null);
                    entity.setFailureReason(truncate(reason, 480));
                    fileRepository.saveAndFlush(entity);
                    return driveId;
                }
                return null;
            }).orElse(null)
        );
        trashDriveFileQuietly(orphanDriveFileId, fileId);
    }

    private void failUploadAndTrashDrive(UUID fileId, String driveFileId, String reason) {
        requiresNewTransactionTemplate.executeWithoutResult(status ->
            fileRepository.findById(fileId).ifPresent(entity -> {
                if (entity.getUploadStatus().isInProgress()) {
                    entity.setUploadStatus(SubmissionFileUploadStatus.FAILED);
                    entity.setDriveResumableSessionUri(null);
                    entity.setDriveFileId(null);
                    entity.setFailureReason(truncate(reason, 480));
                    fileRepository.saveAndFlush(entity);
                }
            })
        );
        trashDriveFileQuietly(driveFileId, fileId);
    }

    private void trashDriveFileQuietly(String driveFileId, UUID fileId) {
        if (driveFileId == null || driveFileId.isBlank()) {
            return;
        }
        try {
            googleDriveClient.trashFile(driveFileId);
            log.info("Trashed orphaned Google Drive file {} for Round 2 upload {}", driveFileId, fileId);
        } catch (RuntimeException ex) {
            log.warn("Drive cleanup failed for orphaned file {} (upload {}): {}", driveFileId, fileId, ex.getMessage());
        }
    }

    private void markRound2InProgressIfEligible(AuthorizedRound2Context ctx) {
        teamPhaseStatusRepository.findByTeamIdAndPhaseId(ctx.team().getId(), ctx.round2Phase().getId())
            .ifPresent(tps -> {
                if (tps.getEligibilityStatus() == TeamPhaseEligibilityStatus.ELIGIBLE) {
                    tps.setEligibilityStatus(TeamPhaseEligibilityStatus.IN_PROGRESS);
                    teamPhaseStatusRepository.saveAndFlush(tps);
                }
            });
    }

    private void syncLegacySubmissionFileFields(PhaseSubmission submission) {
        List<PhaseSubmissionFile> uploaded = fileRepository.findBySubmissionIdAndUploadStatusInOrderByCreatedAtAsc(
            submission.getId(),
            List.of(SubmissionFileUploadStatus.UPLOADED)
        );
        if (uploaded.isEmpty()) {
            submission.setFileName(null);
            submission.setFileSizeBytes(null);
            submission.setFileStorageKey(null);
        } else {
            PhaseSubmissionFile primary = uploaded.get(uploaded.size() - 1);
            submission.setFileName(primary.getSanitizedFilename());
            submission.setFileSizeBytes(primary.getUploadedSizeBytes());
            submission.setFileStorageKey(primary.getDriveFileId());
        }
    }

    private void scheduleDriveTrashAfterCommit(String driveFileId) {
        if (driveFileId == null || driveFileId.isBlank()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        googleDriveClient.trashFile(driveFileId);
                    } catch (RuntimeException ex) {
                        log.warn("Post-commit Drive trash skipped/failed for file {}: {}", driveFileId, ex.getMessage());
                    }
                }
            });
        } else {
            try {
                googleDriveClient.trashFile(driveFileId);
            } catch (RuntimeException ex) {
                log.warn("Drive trash failed for file {}: {}", driveFileId, ex.getMessage());
            }
        }
    }

    private long safeQueryConfirmedBytes(PhaseSubmissionFile file) {
        if (file.getDriveResumableSessionUri() == null || file.getDriveResumableSessionUri().isBlank()) {
            return -1L;
        }
        try {
            DriveUploadChunkResult progress = googleDriveClient.queryUploadProgress(
                file.getDriveResumableSessionUri(),
                file.getExpectedSizeBytes()
            );
            return progress.confirmedBytes();
        } catch (RuntimeException ex) {
            return -1L;
        }
    }

    private void assertSubmissionEditable(PhaseSubmission submission) {
        if (submission.getStatus() != PhaseSubmissionStatus.DRAFT) {
            throw new QuizConflictException(
                "Round 2 submission has already been finalized (" + submission.getStatus() + ") and is locked"
            );
        }
    }

    private Round2ParticipantWorkspaceResponse buildWorkspaceResponse(
        AuthorizedRound2Context ctx,
        PhaseSubmission submission
    ) {
        CompetitionPhase phase = ctx.round2Phase();
        Team team = ctx.team();
        Participant leader = ctx.leader();
        PhaseSubmissionPolicy policy = ctx.policy();

        String windowLockReason = authorizationService.resolveWindowLockReason(phase, ctx.serverNow());
        List<Round2SubmissionFileDto> fileDtos = submission != null
            ? fileRepository.findBySubmissionIdAndUploadStatusInOrderByCreatedAtAsc(
                submission.getId(),
                VISIBLE_FILE_STATUSES
            ).stream().map(this::toFileDto).toList()
            : List.of();

        int activeCount = submission != null
            ? (int) fileRepository.countConsumedSlots(submission.getId())
            : 0;
        int uploadedCount = (int) fileDtos.stream()
            .filter(f -> f.uploadStatus() == SubmissionFileUploadStatus.UPLOADED)
            .count();
        int remainingSlots = Math.max(0, policy.getMaxFilesPerTeam() - activeCount);

        PhaseSubmissionStatus subStatus = submission != null ? submission.getStatus() : PhaseSubmissionStatus.DRAFT;
        TeamPhaseEligibilityStatus r2Eligibility = ctx.round2Eligibility();
        boolean reviewLocked = r2Eligibility == TeamPhaseEligibilityStatus.REJECTED
            || r2Eligibility == TeamPhaseEligibilityStatus.SHORTLISTED;
        boolean draftAndOpen = ctx.isTeamLeader()
            && !reviewLocked
            && windowLockReason == null
            && subStatus == PhaseSubmissionStatus.DRAFT;

        String effectiveLockReason;
        if (!ctx.isTeamLeader()) {
            effectiveLockReason = "View-only access. Only the registered team leader can upload or finalize submissions.";
        } else if (r2Eligibility == TeamPhaseEligibilityStatus.REJECTED) {
            effectiveLockReason = "Round 2 review is complete (Not shortlisted for Round 3). Read-only access.";
        } else if (r2Eligibility == TeamPhaseEligibilityStatus.SHORTLISTED) {
            effectiveLockReason = "Your team is shortlisted for Round 3. Round 2 submission is read-only.";
        } else if (subStatus != PhaseSubmissionStatus.DRAFT) {
            effectiveLockReason = "Final submission recorded (" + subStatus + "). No further changes are permitted.";
        } else {
            effectiveLockReason = windowLockReason;
        }

        SubmissionStateDto submissionDto = new SubmissionStateDto(
            submission != null ? submission.getId() : null,
            submission != null ? submission.getTitle() : "",
            submission != null ? submission.getSummary() : null,
            submission != null ? submission.getNotes() : null,
            submission != null ? submission.getDeliverableUrl() : null,
            subStatus,
            submission != null ? submission.getSubmittedAt() : null,
            submission != null ? submission.getUpdatedAt() : null,
            submission != null && submission.getLastModifiedByParticipant() != null
                ? submission.getLastModifiedByParticipant().getFullName()
                : null,
            submission != null && submission.getSubmittedByParticipant() != null
                ? submission.getSubmittedByParticipant().getFullName()
                : null,
            activeCount,
            uploadedCount,
            remainingSlots,
            draftAndOpen,
            draftAndOpen && policy.isUploadsEnabled(),
            draftAndOpen && policy.isAllowFileRemoval(),
            draftAndOpen && policy.isAllowFileReplacement() && policy.isUploadsEnabled(),
            draftAndOpen && uploadedCount > 0,
            effectiveLockReason,
            fileDtos
        );

        String round1Decision = resolveShortlistDecisionLabel(ctx.round1Status());
        String round3Decision = resolveRound3DecisionLabel(ctx.round2Status(), ctx.round3Status());
        boolean shortlistedForRound3 = ctx.round3Status() != null
            && ctx.round3Status().getEligibilityStatus().canParticipateInPhase();

        return new Round2ParticipantWorkspaceResponse(
            phase.getPhaseCode(),
            phase.getTitle(),
            phase.getDescription(),
            phase.getInstructions(),
            phase.getProblemStatementTitle(),
            phase.getProblemStatementContent(),
            phase.getProblemStatementPublishedAt(),
            phase.getTimezone(),
            phase.getStatus(),
            phase.isEnabled(),
            phase.getSubmissionOpenAt(),
            phase.getSubmissionDeadlineAt(),
            ctx.serverNow(),
            team.getId(),
            team.getTeamRegistrationId(),
            team.getTeamName(),
            team.getCollegeName(),
            leader != null ? leader.getFullName() : "",
            leader != null ? leader.getEmail() : "",
            ctx.isTeamLeader(),
            ctx.round2Eligibility(),
            round1Decision,
            ctx.round1Status() != null ? ctx.round1Status().getDecidedAt() : null,
            round3Decision,
            shortlistedForRound3,
            policyService.toDto(policy),
            submissionDto
        );
    }

    private Round2SubmissionFileDto toFileDto(PhaseSubmissionFile file) {
        String contentType = file.getDetectedMimeType() != null && !file.getDetectedMimeType().isBlank()
            ? file.getDetectedMimeType()
            : file.getDeclaredMimeType();
        return new Round2SubmissionFileDto(
            file.getId(),
            file.getOriginalFilename(),
            file.getSanitizedFilename(),
            file.getFileExtension(),
            file.getDeclaredMimeType(),
            file.getDetectedMimeType(),
            file.getExpectedSizeBytes(),
            file.getUploadedSizeBytes(),
            file.getSha256Checksum(),
            false,
            file.getUploadStatus(),
            file.getReplacesFile() != null ? file.getReplacesFile().getId() : null,
            file.getReplacedByFile() != null ? file.getReplacedByFile().getId() : null,
            file.getFailureReason(),
            file.getUploadedByParticipant() != null ? file.getUploadedByParticipant().getFullName() : "",
            file.getUploadInitializedAt(),
            file.getUploadedAt(),
            fileValidationService.isPreviewable(file.getFileExtension(), contentType)
        );
    }

    private String resolveShortlistDecisionLabel(TeamPhaseStatus status) {
        if (status == null) return "PENDING_REVIEW";
        if (status.getEligibilityStatus() == TeamPhaseEligibilityStatus.SHORTLISTED || status.isShortlistedForNextRound()) {
            return "SHORTLISTED";
        }
        if (status.getEligibilityStatus() == TeamPhaseEligibilityStatus.REJECTED
            || status.getEligibilityStatus() == TeamPhaseEligibilityStatus.NOT_ELIGIBLE) {
            return "NOT_SHORTLISTED";
        }
        return "PENDING_REVIEW";
    }

    private String resolveRound3DecisionLabel(TeamPhaseStatus round2Status, TeamPhaseStatus round3Status) {
        if (round3Status != null && round3Status.getEligibilityStatus().canParticipateInPhase()) {
            return "SHORTLISTED";
        }
        if (round2Status != null && (round2Status.getEligibilityStatus() == TeamPhaseEligibilityStatus.REJECTED
            || round2Status.getEligibilityStatus() == TeamPhaseEligibilityStatus.NOT_ELIGIBLE)) {
            return "NOT_SHORTLISTED";
        }
        if (round2Status != null && round2Status.getEligibilityStatus() == TeamPhaseEligibilityStatus.SHORTLISTED) {
            return "SHORTLISTED";
        }
        return "PENDING_REVIEW";
    }

    private static byte[] readBoundedChunk(InputStream input, int maxBytesToRead) {
        try {
            return input.readNBytes(maxBytesToRead);
        } catch (IOException ex) {
            throw new QuizDomainException("Unable to read uploaded file chunk stream");
        }
    }

    private static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String normalizeSha256(String value) {
        String trimmed = trimToNull(value);
        return trimmed != null ? trimmed.toLowerCase(java.util.Locale.ROOT) : null;
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) return null;
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }

    private record UploadSlotReservation(
        UUID fileId,
        UUID submissionId,
        String existingFolderId,
        String teamRegistrationId,
        InitiateRound2UploadResponse idempotentResponse
    ) {
    }

    private record ConfirmPrepContext(
        Round2ParticipantWorkspaceResponse alreadyConfirmedWorkspace,
        UUID fileId,
        UUID submissionId,
        String submissionDriveFolderId,
        String driveFileId,
        String driveResumableSessionUri,
        long expectedSizeBytes,
        String detectedMimeType,
        long maxFileSizeBytes
    ) {
        private static ConfirmPrepContext alreadyUploaded(Round2ParticipantWorkspaceResponse workspace) {
            return new ConfirmPrepContext(workspace, null, null, null, null, null, 0L, null, 0L);
        }
    }

    private record ChunkPrepContext(PhaseSubmissionFile file, PhaseSubmissionPolicy policy) {
    }

    public record AuthorizedDownloadStream(
        String filename,
        String contentType,
        long contentLength,
        boolean previewable,
        InputStream inputStream
    ) {
    }
}
