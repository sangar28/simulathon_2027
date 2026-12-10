package com.simulathon.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "phase_submission_files")
public class PhaseSubmissionFile {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull(message = "Submission is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submission_id", nullable = false)
    private PhaseSubmission submission;

    @NotNull(message = "Uploader participant is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "uploaded_by_participant_id", nullable = false)
    private Participant uploadedByParticipant;

    @NotBlank
    @Size(max = 255)
    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @NotBlank
    @Size(max = 255)
    @Column(name = "sanitized_filename", nullable = false, length = 255)
    private String sanitizedFilename;

    @NotBlank
    @Size(max = 32)
    @Column(name = "file_extension", nullable = false, length = 32)
    private String fileExtension;

    @Size(max = 150)
    @Column(name = "declared_mime_type", length = 150)
    private String declaredMimeType;

    @Size(max = 150)
    @Column(name = "detected_mime_type", length = 150)
    private String detectedMimeType;

    @Positive
    @Column(name = "expected_size_bytes", nullable = false)
    private long expectedSizeBytes;

    @Column(name = "uploaded_size_bytes")
    private Long uploadedSizeBytes;

    @Size(max = 64)
    @Column(name = "sha256_checksum", length = 64)
    private String sha256Checksum;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "upload_status", nullable = false, length = 32)
    private SubmissionFileUploadStatus uploadStatus = SubmissionFileUploadStatus.PENDING_UPLOAD;

    @Size(max = 128)
    @Column(name = "drive_file_id", length = 128)
    private String driveFileId;

    @Size(max = 128)
    @Column(name = "drive_parent_folder_id", length = 128)
    private String driveParentFolderId;

    @Column(name = "drive_resumable_session_uri", columnDefinition = "TEXT")
    private String driveResumableSessionUri;

    @Size(max = 255)
    @Column(name = "drive_owner_email", length = 255)
    private String driveOwnerEmail;

    @Size(max = 64)
    @Column(name = "drive_md5_checksum", length = 64)
    private String driveMd5Checksum;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "replaces_file_id")
    private PhaseSubmissionFile replacesFile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "replaced_by_file_id")
    private PhaseSubmissionFile replacedByFile;

    @Size(max = 128)
    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Size(max = 500)
    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Column(name = "upload_initialized_at", nullable = false, updatable = false)
    private OffsetDateTime uploadInitializedAt;

    @Column(name = "uploaded_at")
    private OffsetDateTime uploadedAt;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "deleted_by_participant_id")
    private Participant deletedByParticipant;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public PhaseSubmissionFile() {
    }

    @PrePersist
    void onCreate() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (this.uploadInitializedAt == null) {
            this.uploadInitializedAt = now;
        }
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public PhaseSubmission getSubmission() {
        return submission;
    }

    public void setSubmission(PhaseSubmission submission) {
        this.submission = submission;
    }

    public Participant getUploadedByParticipant() {
        return uploadedByParticipant;
    }

    public void setUploadedByParticipant(Participant uploadedByParticipant) {
        this.uploadedByParticipant = uploadedByParticipant;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public void setOriginalFilename(String originalFilename) {
        this.originalFilename = originalFilename;
    }

    public String getSanitizedFilename() {
        return sanitizedFilename;
    }

    public void setSanitizedFilename(String sanitizedFilename) {
        this.sanitizedFilename = sanitizedFilename;
    }

    public String getFileExtension() {
        return fileExtension;
    }

    public void setFileExtension(String fileExtension) {
        this.fileExtension = fileExtension;
    }

    public String getDeclaredMimeType() {
        return declaredMimeType;
    }

    public void setDeclaredMimeType(String declaredMimeType) {
        this.declaredMimeType = declaredMimeType;
    }

    public String getDetectedMimeType() {
        return detectedMimeType;
    }

    public void setDetectedMimeType(String detectedMimeType) {
        this.detectedMimeType = detectedMimeType;
    }

    public long getExpectedSizeBytes() {
        return expectedSizeBytes;
    }

    public void setExpectedSizeBytes(long expectedSizeBytes) {
        this.expectedSizeBytes = expectedSizeBytes;
    }

    public Long getUploadedSizeBytes() {
        return uploadedSizeBytes;
    }

    public void setUploadedSizeBytes(Long uploadedSizeBytes) {
        this.uploadedSizeBytes = uploadedSizeBytes;
    }

    public String getSha256Checksum() {
        return sha256Checksum;
    }

    public void setSha256Checksum(String sha256Checksum) {
        this.sha256Checksum = sha256Checksum;
    }

    public SubmissionFileUploadStatus getUploadStatus() {
        return uploadStatus;
    }

    public void setUploadStatus(SubmissionFileUploadStatus uploadStatus) {
        this.uploadStatus = uploadStatus;
    }

    public String getDriveFileId() {
        return driveFileId;
    }

    public void setDriveFileId(String driveFileId) {
        this.driveFileId = driveFileId;
    }

    public String getDriveParentFolderId() {
        return driveParentFolderId;
    }

    public void setDriveParentFolderId(String driveParentFolderId) {
        this.driveParentFolderId = driveParentFolderId;
    }

    public String getDriveResumableSessionUri() {
        return driveResumableSessionUri;
    }

    public void setDriveResumableSessionUri(String driveResumableSessionUri) {
        this.driveResumableSessionUri = driveResumableSessionUri;
    }

    public String getDriveOwnerEmail() {
        return driveOwnerEmail;
    }

    public void setDriveOwnerEmail(String driveOwnerEmail) {
        this.driveOwnerEmail = driveOwnerEmail;
    }

    public String getDriveMd5Checksum() {
        return driveMd5Checksum;
    }

    public void setDriveMd5Checksum(String driveMd5Checksum) {
        this.driveMd5Checksum = driveMd5Checksum;
    }

    public PhaseSubmissionFile getReplacesFile() {
        return replacesFile;
    }

    public void setReplacesFile(PhaseSubmissionFile replacesFile) {
        this.replacesFile = replacesFile;
    }

    public PhaseSubmissionFile getReplacedByFile() {
        return replacedByFile;
    }

    public void setReplacedByFile(PhaseSubmissionFile replacedByFile) {
        this.replacedByFile = replacedByFile;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public void setFailureReason(String failureReason) {
        this.failureReason = failureReason;
    }

    public OffsetDateTime getUploadInitializedAt() {
        return uploadInitializedAt;
    }

    public void setUploadInitializedAt(OffsetDateTime uploadInitializedAt) {
        this.uploadInitializedAt = uploadInitializedAt;
    }

    public OffsetDateTime getUploadedAt() {
        return uploadedAt;
    }

    public void setUploadedAt(OffsetDateTime uploadedAt) {
        this.uploadedAt = uploadedAt;
    }

    public OffsetDateTime getDeletedAt() {
        return deletedAt;
    }

    public void setDeletedAt(OffsetDateTime deletedAt) {
        this.deletedAt = deletedAt;
    }

    public Participant getDeletedByParticipant() {
        return deletedByParticipant;
    }

    public void setDeletedByParticipant(Participant deletedByParticipant) {
        this.deletedByParticipant = deletedByParticipant;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PhaseSubmissionFile other)) return false;
        return id != null && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
