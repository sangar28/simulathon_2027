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
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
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
    name = "quiz_attempts",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_quiz_attempts_participant_number",
            columnNames = {"quiz_id", "participant_id", "attempt_number"}
        )
    }
)
public class QuizAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull(message = "Quiz is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quiz_id", nullable = false)
    private Quiz quiz;

    @NotNull(message = "Participant is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "participant_id", nullable = false)
    private Participant participant;

    @NotNull(message = "Team is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false)
    private Team team;

    @Positive(message = "Attempt number must be at least 1")
    @Column(name = "attempt_number", nullable = false)
    private int attemptNumber = 1;

    @NotNull(message = "Attempt status is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private QuizAttemptStatus status = QuizAttemptStatus.IN_PROGRESS;

    @NotNull(message = "Start timestamp is required")
    @Column(name = "started_at", nullable = false)
    private OffsetDateTime startedAt;

    @Positive(message = "Duration snapshot must be positive")
    @Column(name = "duration_minutes_snapshot", nullable = false)
    private int durationMinutesSnapshot;

    @NotNull(message = "Server deadline is required")
    @Column(name = "deadline_at", nullable = false)
    private OffsetDateTime deadlineAt;

    @Column(name = "submitted_at")
    private OffsetDateTime submittedAt;

    @Column(name = "auto_submitted", nullable = false)
    private boolean autoSubmitted = false;

    @Column(name = "question_order_seed", nullable = false)
    private long questionOrderSeed = 0L;

    @Min(value = 0)
    @Column(name = "total_questions", nullable = false)
    private int totalQuestions = 0;

    @Min(value = 0)
    @Column(name = "answered_count", nullable = false)
    private int answeredCount = 0;

    @Min(value = 0)
    @Column(name = "correct_count", nullable = false)
    private int correctCount = 0;

    @Min(value = 0)
    @Column(name = "wrong_count", nullable = false)
    private int wrongCount = 0;

    @NotNull
    @Column(name = "score", nullable = false, precision = 10, scale = 2)
    private BigDecimal score = BigDecimal.ZERO;

    @NotNull
    @Column(name = "max_possible_score", nullable = false, precision = 10, scale = 2)
    private BigDecimal maxPossibleScore = BigDecimal.ZERO;

    @Size(max = 64)
    @Column(name = "start_ip", length = 64)
    private String startIp;

    @Size(max = 512)
    @Column(name = "start_user_agent", length = 512)
    private String startUserAgent;

    @Size(max = 64)
    @Column(name = "last_ip", length = 64)
    private String lastIp;

    @Min(value = 0)
    @Column(name = "suspicious_event_count", nullable = false)
    private int suspiciousEventCount = 0;

    @Column(name = "flagged_for_review", nullable = false)
    private boolean flaggedForReview = false;

    @Size(max = 255)
    @Column(name = "review_flag_reason", length = 255)
    private String reviewFlagReason;

    @Min(value = 0)
    @Column(name = "tab_switch_count", nullable = false)
    private int tabSwitchCount = 0;

    @Min(value = 0)
    @Column(name = "fullscreen_exit_count", nullable = false)
    private int fullscreenExitCount = 0;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public QuizAttempt() {
    }

    @AssertTrue(message = "Attempt deadlineAt must be strictly after startedAt")
    public boolean isValidDeadline() {
        return startedAt == null || deadlineAt == null || deadlineAt.isAfter(startedAt);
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

    public Participant getParticipant() {
        return participant;
    }

    public void setParticipant(Participant participant) {
        this.participant = participant;
    }

    public Team getTeam() {
        return team;
    }

    public void setTeam(Team team) {
        this.team = team;
    }

    public int getAttemptNumber() {
        return attemptNumber;
    }

    public void setAttemptNumber(int attemptNumber) {
        this.attemptNumber = attemptNumber;
    }

    public QuizAttemptStatus getStatus() {
        return status;
    }

    public void setStatus(QuizAttemptStatus status) {
        this.status = status;
    }

    public OffsetDateTime getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(OffsetDateTime startedAt) {
        this.startedAt = startedAt;
    }

    public int getDurationMinutesSnapshot() {
        return durationMinutesSnapshot;
    }

    public void setDurationMinutesSnapshot(int durationMinutesSnapshot) {
        this.durationMinutesSnapshot = durationMinutesSnapshot;
    }

    public OffsetDateTime getDeadlineAt() {
        return deadlineAt;
    }

    public void setDeadlineAt(OffsetDateTime deadlineAt) {
        this.deadlineAt = deadlineAt;
    }

    public OffsetDateTime getSubmittedAt() {
        return submittedAt;
    }

    public void setSubmittedAt(OffsetDateTime submittedAt) {
        this.submittedAt = submittedAt;
    }

    public boolean isAutoSubmitted() {
        return autoSubmitted;
    }

    public void setAutoSubmitted(boolean autoSubmitted) {
        this.autoSubmitted = autoSubmitted;
    }

    public long getQuestionOrderSeed() {
        return questionOrderSeed;
    }

    public void setQuestionOrderSeed(long questionOrderSeed) {
        this.questionOrderSeed = questionOrderSeed;
    }

    public int getTotalQuestions() {
        return totalQuestions;
    }

    public void setTotalQuestions(int totalQuestions) {
        this.totalQuestions = totalQuestions;
    }

    public int getAnsweredCount() {
        return answeredCount;
    }

    public void setAnsweredCount(int answeredCount) {
        this.answeredCount = answeredCount;
    }

    public int getCorrectCount() {
        return correctCount;
    }

    public void setCorrectCount(int correctCount) {
        this.correctCount = correctCount;
    }

    public int getWrongCount() {
        return wrongCount;
    }

    public void setWrongCount(int wrongCount) {
        this.wrongCount = wrongCount;
    }

    public BigDecimal getScore() {
        return score;
    }

    public void setScore(BigDecimal score) {
        this.score = score;
    }

    public BigDecimal getMaxPossibleScore() {
        return maxPossibleScore;
    }

    public void setMaxPossibleScore(BigDecimal maxPossibleScore) {
        this.maxPossibleScore = maxPossibleScore;
    }

    public String getStartIp() {
        return startIp;
    }

    public void setStartIp(String startIp) {
        this.startIp = startIp;
    }

    public String getStartUserAgent() {
        return startUserAgent;
    }

    public void setStartUserAgent(String startUserAgent) {
        this.startUserAgent = startUserAgent;
    }

    public String getLastIp() {
        return lastIp;
    }

    public void setLastIp(String lastIp) {
        this.lastIp = lastIp;
    }

    public int getSuspiciousEventCount() {
        return suspiciousEventCount;
    }

    public void setSuspiciousEventCount(int suspiciousEventCount) {
        this.suspiciousEventCount = suspiciousEventCount;
    }

    public boolean isFlaggedForReview() {
        return flaggedForReview;
    }

    public void setFlaggedForReview(boolean flaggedForReview) {
        this.flaggedForReview = flaggedForReview;
    }

    public String getReviewFlagReason() {
        return reviewFlagReason;
    }

    public void setReviewFlagReason(String reviewFlagReason) {
        this.reviewFlagReason = reviewFlagReason;
    }

    public int getTabSwitchCount() {
        return tabSwitchCount;
    }

    public void setTabSwitchCount(int tabSwitchCount) {
        this.tabSwitchCount = tabSwitchCount;
    }

    public int getFullscreenExitCount() {
        return fullscreenExitCount;
    }

    public void setFullscreenExitCount(int fullscreenExitCount) {
        this.fullscreenExitCount = fullscreenExitCount;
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
        if (!(o instanceof QuizAttempt other)) {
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
        return "QuizAttempt{"
            + "id=" + id
            + ", attemptNumber=" + attemptNumber
            + ", status=" + status
            + ", startedAt=" + startedAt
            + ", deadlineAt=" + deadlineAt
            + ", score=" + score
            + '}';
    }
}
