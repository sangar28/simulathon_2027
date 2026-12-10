package com.simulathon.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
    name = "phase_submission_policies",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_phase_submission_policies_phase", columnNames = "phase_id")
    }
)
public class PhaseSubmissionPolicy {

    public static final long DEFAULT_MAX_FILE_SIZE_BYTES = 50L * 1024L * 1024L;
    public static final int DEFAULT_MAX_FILES_PER_TEAM = 10;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull(message = "Competition phase is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "phase_id", nullable = false)
    private CompetitionPhase phase;

    @Positive(message = "Maximum individual file size must be positive")
    @Column(name = "max_file_size_bytes", nullable = false)
    private long maxFileSizeBytes = DEFAULT_MAX_FILE_SIZE_BYTES;

    @Positive(message = "Maximum files per team must be positive")
    @Column(name = "max_files_per_team", nullable = false)
    private int maxFilesPerTeam = DEFAULT_MAX_FILES_PER_TEAM;

    @NotBlank(message = "Allowed extensions JSON is required")
    @Column(name = "allowed_extensions_json", nullable = false, columnDefinition = "TEXT")
    private String allowedExtensionsJson = "[\"pdf\",\"png\",\"jpg\",\"jpeg\",\"docx\",\"pptx\",\"zip\",\"step\",\"stp\",\"stl\"]";

    @NotBlank(message = "Allowed MIME types JSON is required")
    @Column(name = "allowed_mime_types_json", nullable = false, columnDefinition = "TEXT")
    private String allowedMimeTypesJson = "[\"application/pdf\",\"image/png\",\"image/jpeg\",\"application/vnd.openxmlformats-officedocument.wordprocessingml.document\",\"application/vnd.openxmlformats-officedocument.presentationml.presentation\",\"application/zip\",\"application/x-zip-compressed\",\"application/step\",\"model/step\",\"application/sla\",\"model/stl\",\"application/octet-stream\"]";

    @Column(name = "uploads_enabled", nullable = false)
    private boolean uploadsEnabled = true;

    @Column(name = "allow_file_removal", nullable = false)
    private boolean allowFileRemoval = true;

    @Column(name = "allow_file_replacement", nullable = false)
    private boolean allowFileReplacement = true;

    @Size(max = 255)
    @Column(name = "prescribed_template_name", length = 255)
    private String prescribedTemplateName;

    @Size(max = 1000)
    @Column(name = "prescribed_template_url", length = 1000)
    private String prescribedTemplateUrl;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_admin_id")
    private Admin updatedByAdmin;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public PhaseSubmissionPolicy() {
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

    public CompetitionPhase getPhase() {
        return phase;
    }

    public void setPhase(CompetitionPhase phase) {
        this.phase = phase;
    }

    public long getMaxFileSizeBytes() {
        return maxFileSizeBytes;
    }

    public void setMaxFileSizeBytes(long maxFileSizeBytes) {
        this.maxFileSizeBytes = maxFileSizeBytes;
    }

    public int getMaxFilesPerTeam() {
        return maxFilesPerTeam;
    }

    public void setMaxFilesPerTeam(int maxFilesPerTeam) {
        this.maxFilesPerTeam = maxFilesPerTeam;
    }

    public String getAllowedExtensionsJson() {
        return allowedExtensionsJson;
    }

    public void setAllowedExtensionsJson(String allowedExtensionsJson) {
        this.allowedExtensionsJson = allowedExtensionsJson;
    }

    public String getAllowedMimeTypesJson() {
        return allowedMimeTypesJson;
    }

    public void setAllowedMimeTypesJson(String allowedMimeTypesJson) {
        this.allowedMimeTypesJson = allowedMimeTypesJson;
    }

    public boolean isUploadsEnabled() {
        return uploadsEnabled;
    }

    public void setUploadsEnabled(boolean uploadsEnabled) {
        this.uploadsEnabled = uploadsEnabled;
    }

    public boolean isAllowFileRemoval() {
        return allowFileRemoval;
    }

    public void setAllowFileRemoval(boolean allowFileRemoval) {
        this.allowFileRemoval = allowFileRemoval;
    }

    public boolean isAllowFileReplacement() {
        return allowFileReplacement;
    }

    public void setAllowFileReplacement(boolean allowFileReplacement) {
        this.allowFileReplacement = allowFileReplacement;
    }

    public String getPrescribedTemplateName() {
        return prescribedTemplateName;
    }

    public void setPrescribedTemplateName(String prescribedTemplateName) {
        this.prescribedTemplateName = prescribedTemplateName;
    }

    public String getPrescribedTemplateUrl() {
        return prescribedTemplateUrl;
    }

    public void setPrescribedTemplateUrl(String prescribedTemplateUrl) {
        this.prescribedTemplateUrl = prescribedTemplateUrl;
    }

    public Admin getUpdatedByAdmin() {
        return updatedByAdmin;
    }

    public void setUpdatedByAdmin(Admin updatedByAdmin) {
        this.updatedByAdmin = updatedByAdmin;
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
        if (!(o instanceof PhaseSubmissionPolicy other)) return false;
        return id != null && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
