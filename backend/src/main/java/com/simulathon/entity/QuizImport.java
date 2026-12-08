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
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "quiz_imports")
public class QuizImport {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull(message = "Quiz is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quiz_id", nullable = false)
    private Quiz quiz;

    @NotNull(message = "Uploading admin is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "uploaded_by_admin_id", nullable = false)
    private Admin uploadedByAdmin;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "confirmed_by_admin_id")
    private Admin confirmedByAdmin;

    @NotBlank(message = "Original filename is required")
    @Size(max = 255, message = "Original filename must not exceed 255 characters")
    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @NotBlank(message = "Content type is required")
    @Size(max = 120, message = "Content type must not exceed 120 characters")
    @Column(name = "content_type", nullable = false, length = 120)
    private String contentType;

    @Positive(message = "File size must be positive")
    @Column(name = "file_size_bytes", nullable = false)
    private long fileSizeBytes;

    @NotBlank(message = "File SHA-256 hash is required")
    @Size(min = 64, max = 64, message = "File SHA-256 hash must be 64 characters")
    @Column(name = "file_sha256", nullable = false, length = 64)
    private String fileSha256;

    @NotNull(message = "Import status is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private QuizImportStatus status = QuizImportStatus.UPLOADED;

    @Min(value = 0, message = "Total rows cannot be negative")
    @Column(name = "total_rows", nullable = false)
    private int totalRows = 0;

    @Min(value = 0, message = "Valid rows cannot be negative")
    @Column(name = "valid_rows", nullable = false)
    private int validRows = 0;

    @Min(value = 0, message = "Invalid rows cannot be negative")
    @Column(name = "invalid_rows", nullable = false)
    private int invalidRows = 0;

    @Min(value = 0, message = "Imported count cannot be negative")
    @Column(name = "imported_count", nullable = false)
    private int importedCount = 0;

    @Column(name = "validation_errors_json", columnDefinition = "TEXT")
    private String validationErrorsJson;

    @Column(name = "preview_payload_json", columnDefinition = "TEXT")
    private String previewPayloadJson;

    @Column(name = "confirmed_at")
    private OffsetDateTime confirmedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public QuizImport() {
    }

    @AssertTrue(message = "Valid plus invalid row counts must not exceed total rows")
    public boolean isValidRowCounts() {
        return validRows + invalidRows <= totalRows;
    }

    @PrePersist
    void onCreate() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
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

    public Quiz getQuiz() {
        return quiz;
    }

    public void setQuiz(Quiz quiz) {
        this.quiz = quiz;
    }

    public Admin getUploadedByAdmin() {
        return uploadedByAdmin;
    }

    public void setUploadedByAdmin(Admin uploadedByAdmin) {
        this.uploadedByAdmin = uploadedByAdmin;
    }

    public Admin getConfirmedByAdmin() {
        return confirmedByAdmin;
    }

    public void setConfirmedByAdmin(Admin confirmedByAdmin) {
        this.confirmedByAdmin = confirmedByAdmin;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public void setOriginalFilename(String originalFilename) {
        this.originalFilename = originalFilename;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public long getFileSizeBytes() {
        return fileSizeBytes;
    }

    public void setFileSizeBytes(long fileSizeBytes) {
        this.fileSizeBytes = fileSizeBytes;
    }

    public String getFileSha256() {
        return fileSha256;
    }

    public void setFileSha256(String fileSha256) {
        this.fileSha256 = fileSha256;
    }

    public QuizImportStatus getStatus() {
        return status;
    }

    public void setStatus(QuizImportStatus status) {
        this.status = status;
    }

    public int getTotalRows() {
        return totalRows;
    }

    public void setTotalRows(int totalRows) {
        this.totalRows = totalRows;
    }

    public int getValidRows() {
        return validRows;
    }

    public void setValidRows(int validRows) {
        this.validRows = validRows;
    }

    public int getInvalidRows() {
        return invalidRows;
    }

    public void setInvalidRows(int invalidRows) {
        this.invalidRows = invalidRows;
    }

    public int getImportedCount() {
        return importedCount;
    }

    public void setImportedCount(int importedCount) {
        this.importedCount = importedCount;
    }

    public String getValidationErrorsJson() {
        return validationErrorsJson;
    }

    public void setValidationErrorsJson(String validationErrorsJson) {
        this.validationErrorsJson = validationErrorsJson;
    }

    public String getPreviewPayloadJson() {
        return previewPayloadJson;
    }

    public void setPreviewPayloadJson(String previewPayloadJson) {
        this.previewPayloadJson = previewPayloadJson;
    }

    public OffsetDateTime getConfirmedAt() {
        return confirmedAt;
    }

    public void setConfirmedAt(OffsetDateTime confirmedAt) {
        this.confirmedAt = confirmedAt;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(OffsetDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof QuizImport other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "QuizImport{"
            + "id=" + id
            + ", originalFilename='" + originalFilename + '\''
            + ", status=" + status
            + ", totalRows=" + totalRows
            + ", validRows=" + validRows
            + ", invalidRows=" + invalidRows
            + '}';
    }
}
