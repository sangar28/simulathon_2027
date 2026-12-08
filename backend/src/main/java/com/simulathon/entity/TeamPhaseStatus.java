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
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
    name = "team_phase_statuses",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_team_phase_statuses_team_phase", columnNames = {"team_id", "phase_id"})
    }
)
public class TeamPhaseStatus {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull(message = "Team is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false)
    private Team team;

    @NotNull(message = "Competition phase is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "phase_id", nullable = false)
    private CompetitionPhase phase;

    @NotNull(message = "Eligibility status is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "eligibility_status", nullable = false, length = 32)
    private TeamPhaseEligibilityStatus eligibilityStatus = TeamPhaseEligibilityStatus.ELIGIBLE;

    @Column(name = "shortlisted_for_next_round", nullable = false)
    private boolean shortlistedForNextRound = false;

    @Column(name = "evaluation_score", precision = 10, scale = 2)
    private BigDecimal evaluationScore;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decided_by_admin_id")
    private Admin decidedByAdmin;

    @Column(name = "decided_at")
    private OffsetDateTime decidedAt;

    @Column(name = "admin_remarks", columnDefinition = "TEXT")
    private String adminRemarks;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public TeamPhaseStatus() {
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

    public Team getTeam() {
        return team;
    }

    public void setTeam(Team team) {
        this.team = team;
    }

    public CompetitionPhase getPhase() {
        return phase;
    }

    public void setPhase(CompetitionPhase phase) {
        this.phase = phase;
    }

    public TeamPhaseEligibilityStatus getEligibilityStatus() {
        return eligibilityStatus;
    }

    public void setEligibilityStatus(TeamPhaseEligibilityStatus eligibilityStatus) {
        this.eligibilityStatus = eligibilityStatus;
    }

    public boolean isShortlistedForNextRound() {
        return shortlistedForNextRound;
    }

    public void setShortlistedForNextRound(boolean shortlistedForNextRound) {
        this.shortlistedForNextRound = shortlistedForNextRound;
    }

    public BigDecimal getEvaluationScore() {
        return evaluationScore;
    }

    public void setEvaluationScore(BigDecimal evaluationScore) {
        this.evaluationScore = evaluationScore;
    }

    public Admin getDecidedByAdmin() {
        return decidedByAdmin;
    }

    public void setDecidedByAdmin(Admin decidedByAdmin) {
        this.decidedByAdmin = decidedByAdmin;
    }

    public OffsetDateTime getDecidedAt() {
        return decidedAt;
    }

    public void setDecidedAt(OffsetDateTime decidedAt) {
        this.decidedAt = decidedAt;
    }

    public String getAdminRemarks() {
        return adminRemarks;
    }

    public void setAdminRemarks(String adminRemarks) {
        this.adminRemarks = adminRemarks;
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
        if (!(o instanceof TeamPhaseStatus other)) {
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
        return "TeamPhaseStatus{"
            + "id=" + id
            + ", eligibilityStatus=" + eligibilityStatus
            + ", shortlistedForNextRound=" + shortlistedForNextRound
            + ", evaluationScore=" + evaluationScore
            + '}';
    }
}
