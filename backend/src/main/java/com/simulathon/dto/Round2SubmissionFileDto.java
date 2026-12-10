package com.simulathon.dto;

import com.simulathon.entity.SubmissionFileUploadStatus;
import java.time.OffsetDateTime;
import java.util.UUID;

public record Round2SubmissionFileDto(
    UUID id,
    String originalFilename,
    String sanitizedFilename,
    String fileExtension,
    String declaredMimeType,
    String detectedMimeType,
    long expectedSizeBytes,
    Long uploadedSizeBytes,
    /**
     * Untrusted client-supplied SHA-256 metadata captured at initiation time; check {@code clientChecksumVerified}.
     */
    String sha256Checksum,
    boolean clientChecksumVerified,
    SubmissionFileUploadStatus uploadStatus,
    UUID replacesFileId,
    UUID replacedByFileId,
    String failureReason,
    String uploadedByParticipantName,
    OffsetDateTime uploadInitializedAt,
    OffsetDateTime uploadedAt,
    boolean previewable
) {
}
