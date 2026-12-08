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
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
    name = "team_quiz_results",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_team_quiz_results_quiz_team", columnNames = {"quiz_id", "team_id"})
    }
)
public class TeamQuizResult {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull(message = "Quiz is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quiz_id", nullable = false)
    private Quiz quiz;

    @NotNull(message = "Team is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false)
    private Team team;

    @Positive(message = "Total registered members must be positive")
    @Column(name = "total_registered_members", nullable = false)
    private int totalRegisteredMembers;

    @Min(value = 0)
    @Column(name = "attempted_members_count", nullable = false)
    private int attemptedMembersCount = 0;

    @Min(value = 0)
    @Column(name = "completed_attempts_count", nullable = false)
    private int completedAttemptsCount = 0;

    @Min(value = 0)
    @Column(name = "absent_members_count", nullable = false)
    private int absentMembersCount;

    @NotNull
    @Column(name = "total_score_sum", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalScoreSum = BigDecimal.ZERO;

    @NotNull
    @Column(name = "team_average_score", nullable = false, precision = 10, scale = 2)
    private BigDecimal teamAverageScore = BigDecimal.ZERO;

    @NotNull
    @DecimalMin(value = "0.00")
    @Column(name = "qualifying_mark_snapshot", nullable = false, precision = 10, scale = 2)
    private BigDecimal qualifyingMarkSnapshot = BigDecimal.ZERO;

    @Column(name = "meets_qualifying_mark", nullable = false)
    private boolean meetsQualifyingMark = false;

    @NotNull
    @Column(name = "calculated_at", nullable = false)
    private OffsetDateTime calculatedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public TeamQuizResult() {
    }

    @AssertTrue(message = "Completed and absent counts must equal total registered team members")
    public boolean isValidAttendancePartition() {
        return totalRegisteredMembers > 0
            && completedAttemptsCount >= 0
            && absentMembersCount >= 0
            && completedAttemptsCount <= totalRegisteredMembers
            && (completedAttemptsCount + absentMembersCount) == totalRegisteredMembers;
    }

    @PrePersist
    void onCreate() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (this.calculatedAt == null) {
            this.calculatedAt = now;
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

    public Quiz getQuiz() {
        return quiz;
    }

    public void setQuiz(Quiz quiz) {
        this.quiz = quiz;
    }

    public Team getTeam() {
        return team;
    }

    public void setTeam(Team team) {
        this.team = team;
    }

    public int getTotalRegisteredMembers() {
        return totalRegisteredMembers;
    }

    public void setTotalRegisteredMembers(int totalRegisteredMembers) {
        this.totalRegisteredMembers = totalRegisteredMembers;
    }

    public int getAttemptedMembersCount() {
        return attemptedMembersCount;
    }

    public void setAttemptedMembersCount(int attemptedMembersCount) {
        this.attemptedMembersCount = attemptedMembersCount;
    }

    public int getCompletedAttemptsCount() {
        return completedAttemptsCount;
    }

    public void setCompletedAttemptsCount(int completedAttemptsCount) {
        this.completedAttemptsCount = completedAttemptsCount;
    }

    public int getAbsentMembersCount() {
        return absentMembersCount;
    }

    public void setAbsentMembersCount(int absentMembersCount) {
        this.absentMembersCount = absentMembersCount;
    }

    public BigDecimal getTotalScoreSum() {
        return totalScoreSum;
    }

    public void setTotalScoreSum(BigDecimal totalScoreSum) {
        this.totalScoreSum = totalScoreSum;
    }

    public BigDecimal getTeamAverageScore() {
        return teamAverageScore;
    }

    public void setTeamAverageScore(BigDecimal teamAverageScore) {
        this.teamAverageScore = teamAverageScore;
    }

    public BigDecimal getQualifyingMarkSnapshot() {
        return qualifyingMarkSnapshot;
    }

    public void setQualifyingMarkSnapshot(BigDecimal qualifyingMarkSnapshot) {
        this.qualifyingMarkSnapshot = qualifyingMarkSnapshot;
    }

    public boolean isMeetsQualifyingMark() {
        return meetsQualifyingMark;
    }

    public void setMeetsQualifyingMark(boolean meetsQualifyingMark) {
        this.meetsQualifyingMark = meetsQualifyingMark;
    }

    public OffsetDateTime getCalculatedAt() {
        return calculatedAt;
    }

    public void setCalculatedAt(OffsetDateTime calculatedAt) {
        this.calculatedAt = calculatedAt;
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
        if (!(o instanceof TeamQuizResult other)) {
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
        return "TeamQuizResult{"
            + "id=" + id
            + ", totalRegisteredMembers=" + totalRegisteredMembers
            + ", completedAttemptsCount=" + completedAttemptsCount
            + ", absentMembersCount=" + absentMembersCount
            + ", totalScoreSum=" + totalScoreSum
            + ", teamAverageScore=" + teamAverageScore
            + ", meetsQualifyingMark=" + meetsQualifyingMark
            + '}';
    }
}
