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
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
    name = "phase_submissions",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_phase_submissions_phase_team", columnNames = {"phase_id", "team_id"})
    }
)
public class PhaseSubmission {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull(message = "Competition phase is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "phase_id", nullable = false)
    private CompetitionPhase phase;

    @NotNull(message = "Team is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false)
    private Team team;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "submitted_by_participant_id")
    private Participant submittedByParticipant;

    @NotBlank(message = "Submission title is required")
    @Size(max = 200, message = "Submission title must not exceed 200 characters")
    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "summary", columnDefinition = "TEXT")
    private String summary;

    @Size(max = 1000)
    @Column(name = "deliverable_url", length = 1000)
    private String deliverableUrl;

    @Size(max = 512)
    @Column(name = "file_storage_key", length = 512)
    private String fileStorageKey;

    @Size(max = 255)
    @Column(name = "file_name", length = 255)
    private String fileName;

    @Positive(message = "File size must be positive when provided")
    @Column(name = "file_size_bytes")
    private Long fileSizeBytes;

    @NotNull(message = "Submission status is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private PhaseSubmissionStatus status = PhaseSubmissionStatus.DRAFT;

    @Column(name = "submitted_at")
    private OffsetDateTime submittedAt;

    @Column(name = "evaluation_score", precision = 10, scale = 2)
    private BigDecimal evaluationScore;

    @Column(name = "evaluation_remarks", columnDefinition = "TEXT")
    private String evaluationRemarks;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "evaluated_by_admin_id")
    private Admin evaluatedByAdmin;

    @Column(name = "evaluated_at")
    private OffsetDateTime evaluatedAt;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Size(max = 128)
    @Column(name = "drive_folder_id", length = 128)
    private String driveFolderId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "last_modified_by_participant_id")
    private Participant lastModifiedByParticipant;

    @Column(name = "evaluation_criteria_version")
    private Integer evaluationCriteriaVersion;

    @Column(name = "evaluation_finalized", nullable = false)
    private boolean evaluationFinalized = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public PhaseSubmission() {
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

    public Team getTeam() {
        return team;
    }

    public void setTeam(Team team) {
        this.team = team;
    }

    public Participant getSubmittedByParticipant() {
        return submittedByParticipant;
    }

    public void setSubmittedByParticipant(Participant submittedByParticipant) {
        this.submittedByParticipant = submittedByParticipant;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getDeliverableUrl() {
        return deliverableUrl;
    }

    public void setDeliverableUrl(String deliverableUrl) {
        this.deliverableUrl = deliverableUrl;
    }

    public String getFileStorageKey() {
        return fileStorageKey;
    }

    public void setFileStorageKey(String fileStorageKey) {
        this.fileStorageKey = fileStorageKey;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public Long getFileSizeBytes() {
        return fileSizeBytes;
    }

    public void setFileSizeBytes(Long fileSizeBytes) {
        this.fileSizeBytes = fileSizeBytes;
    }

    public PhaseSubmissionStatus getStatus() {
        return status;
    }

    public void setStatus(PhaseSubmissionStatus status) {
        this.status = status;
    }

    public OffsetDateTime getSubmittedAt() {
        return submittedAt;
    }

    public void setSubmittedAt(OffsetDateTime submittedAt) {
        this.submittedAt = submittedAt;
    }

    public BigDecimal getEvaluationScore() {
        return evaluationScore;
    }

    public void setEvaluationScore(BigDecimal evaluationScore) {
        this.evaluationScore = evaluationScore;
    }

    public String getEvaluationRemarks() {
        return evaluationRemarks;
    }

    public void setEvaluationRemarks(String evaluationRemarks) {
        this.evaluationRemarks = evaluationRemarks;
    }

    public Admin getEvaluatedByAdmin() {
        return evaluatedByAdmin;
    }

    public void setEvaluatedByAdmin(Admin evaluatedByAdmin) {
        this.evaluatedByAdmin = evaluatedByAdmin;
    }

    public OffsetDateTime getEvaluatedAt() {
        return evaluatedAt;
    }

    public void setEvaluatedAt(OffsetDateTime evaluatedAt) {
        this.evaluatedAt = evaluatedAt;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public String getDriveFolderId() {
        return driveFolderId;
    }

    public void setDriveFolderId(String driveFolderId) {
        this.driveFolderId = driveFolderId;
    }

    public Participant getLastModifiedByParticipant() {
        return lastModifiedByParticipant;
    }

    public void setLastModifiedByParticipant(Participant lastModifiedByParticipant) {
        this.lastModifiedByParticipant = lastModifiedByParticipant;
    }

    public Integer getEvaluationCriteriaVersion() {
        return evaluationCriteriaVersion;
    }

    public void setEvaluationCriteriaVersion(Integer evaluationCriteriaVersion) {
        this.evaluationCriteriaVersion = evaluationCriteriaVersion;
    }

    public boolean isEvaluationFinalized() {
        return evaluationFinalized;
    }

    public void setEvaluationFinalized(boolean evaluationFinalized) {
        this.evaluationFinalized = evaluationFinalized;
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
        if (!(o instanceof PhaseSubmission other)) {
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
        return "PhaseSubmission{"
            + "id=" + id
            + ", title='" + title + '\''
            + ", status=" + status
            + ", submittedAt=" + submittedAt
            + '}';
    }
}
