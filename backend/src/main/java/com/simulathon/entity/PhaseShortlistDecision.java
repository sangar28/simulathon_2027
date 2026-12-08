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
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "phase_shortlist_decisions")
public class PhaseShortlistDecision {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull(message = "Team phase status is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_phase_status_id", nullable = false)
    private TeamPhaseStatus teamPhaseStatus;

    @NotNull(message = "Team is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false)
    private Team team;

    @NotNull(message = "Source phase is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "source_phase_id", nullable = false)
    private CompetitionPhase sourcePhase;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_phase_id")
    private CompetitionPhase targetPhase;

    @NotNull(message = "Decision type is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "decision", nullable = false, length = 32)
    private ShortlistDecisionType decision;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", length = 32)
    private TeamPhaseEligibilityStatus previousStatus;

    @NotNull(message = "New status is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, length = 32)
    private TeamPhaseEligibilityStatus newStatus;

    @Column(name = "reference_score", precision = 10, scale = 2)
    private BigDecimal referenceScore;

    @Column(name = "qualifying_threshold_snapshot", precision = 10, scale = 2)
    private BigDecimal qualifyingThresholdSnapshot;

    @Column(name = "remarks", columnDefinition = "TEXT")
    private String remarks;

    @NotNull(message = "Deciding admin is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "decided_by_admin_id", nullable = false)
    private Admin decidedByAdmin;

    @NotNull
    @Column(name = "decided_at", nullable = false)
    private OffsetDateTime decidedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    public PhaseShortlistDecision() {
    }

    @PrePersist
    void onCreate() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (this.decidedAt == null) {
            this.decidedAt = now;
        }
        if (this.createdAt == null) {
            this.createdAt = now;
        }
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public TeamPhaseStatus getTeamPhaseStatus() {
        return teamPhaseStatus;
    }

    public void setTeamPhaseStatus(TeamPhaseStatus teamPhaseStatus) {
        this.teamPhaseStatus = teamPhaseStatus;
    }

    public Team getTeam() {
        return team;
    }

    public void setTeam(Team team) {
        this.team = team;
    }

    public CompetitionPhase getSourcePhase() {
        return sourcePhase;
    }

    public void setSourcePhase(CompetitionPhase sourcePhase) {
        this.sourcePhase = sourcePhase;
    }

    public CompetitionPhase getTargetPhase() {
        return targetPhase;
    }

    public void setTargetPhase(CompetitionPhase targetPhase) {
        this.targetPhase = targetPhase;
    }

    public ShortlistDecisionType getDecision() {
        return decision;
    }

    public void setDecision(ShortlistDecisionType decision) {
        this.decision = decision;
    }

    public TeamPhaseEligibilityStatus getPreviousStatus() {
        return previousStatus;
    }

    public void setPreviousStatus(TeamPhaseEligibilityStatus previousStatus) {
        this.previousStatus = previousStatus;
    }

    public TeamPhaseEligibilityStatus getNewStatus() {
        return newStatus;
    }

    public void setNewStatus(TeamPhaseEligibilityStatus newStatus) {
        this.newStatus = newStatus;
    }

    public BigDecimal getReferenceScore() {
        return referenceScore;
    }

    public void setReferenceScore(BigDecimal referenceScore) {
        this.referenceScore = referenceScore;
    }

    public BigDecimal getQualifyingThresholdSnapshot() {
        return qualifyingThresholdSnapshot;
    }

    public void setQualifyingThresholdSnapshot(BigDecimal qualifyingThresholdSnapshot) {
        this.qualifyingThresholdSnapshot = qualifyingThresholdSnapshot;
    }

    public String getRemarks() {
        return remarks;
    }

    public void setRemarks(String remarks) {
        this.remarks = remarks;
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

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof PhaseShortlistDecision other)) {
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
        return "PhaseShortlistDecision{"
            + "id=" + id
            + ", decision=" + decision
            + ", previousStatus=" + previousStatus
            + ", newStatus=" + newStatus
            + ", decidedAt=" + decidedAt
            + '}';
    }
}
