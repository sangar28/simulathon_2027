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
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "phase_submission_evaluations")
public class PhaseSubmissionEvaluation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submission_id", nullable = false)
    private PhaseSubmission submission;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "criteria_version_id", nullable = false)
    private PhaseEvaluationCriteriaVersion criteriaVersion;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "evaluation_status", nullable = false, length = 32)
    private EvaluationStatus evaluationStatus = EvaluationStatus.DRAFT;

    @NotNull
    @Column(name = "total_weighted_score", nullable = false, precision = 10, scale = 2)
    private BigDecimal totalWeightedScore;

    @Column(name = "remarks", columnDefinition = "TEXT")
    private String remarks;

    @NotBlank
    @Column(name = "criterion_scores_json", nullable = false, columnDefinition = "TEXT")
    private String criterionScoresJson;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "evaluated_by_admin_id", nullable = false)
    private Admin evaluatedByAdmin;

    @Column(name = "finalized_at")
    private OffsetDateTime finalizedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public PhaseSubmissionEvaluation() {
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

    public PhaseSubmission getSubmission() {
        return submission;
    }

    public void setSubmission(PhaseSubmission submission) {
        this.submission = submission;
    }

    public PhaseEvaluationCriteriaVersion getCriteriaVersion() {
        return criteriaVersion;
    }

    public void setCriteriaVersion(PhaseEvaluationCriteriaVersion criteriaVersion) {
        this.criteriaVersion = criteriaVersion;
    }

    public EvaluationStatus getEvaluationStatus() {
        return evaluationStatus;
    }

    public void setEvaluationStatus(EvaluationStatus evaluationStatus) {
        this.evaluationStatus = evaluationStatus;
    }

    public BigDecimal getTotalWeightedScore() {
        return totalWeightedScore;
    }

    public void setTotalWeightedScore(BigDecimal totalWeightedScore) {
        this.totalWeightedScore = totalWeightedScore;
    }

    public String getRemarks() {
        return remarks;
    }

    public void setRemarks(String remarks) {
        this.remarks = remarks;
    }

    public String getCriterionScoresJson() {
        return criterionScoresJson;
    }

    public void setCriterionScoresJson(String criterionScoresJson) {
        this.criterionScoresJson = criterionScoresJson;
    }

    public Admin getEvaluatedByAdmin() {
        return evaluatedByAdmin;
    }

    public void setEvaluatedByAdmin(Admin evaluatedByAdmin) {
        this.evaluatedByAdmin = evaluatedByAdmin;
    }

    public OffsetDateTime getFinalizedAt() {
        return finalizedAt;
    }

    public void setFinalizedAt(OffsetDateTime finalizedAt) {
        this.finalizedAt = finalizedAt;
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
        if (!(o instanceof PhaseSubmissionEvaluation other)) return false;
        return id != null && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
