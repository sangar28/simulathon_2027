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
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "quizzes")
public class Quiz {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull(message = "Competition phase is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "phase_id", nullable = false)
    private CompetitionPhase phase;

    @NotBlank(message = "Quiz title is required")
    @Size(max = 200, message = "Quiz title must not exceed 200 characters")
    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "instructions", columnDefinition = "TEXT")
    private String instructions;

    @NotNull(message = "Quiz status is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private QuizStatus status = QuizStatus.DRAFT;

    @Min(value = 1, message = "Duration must be at least 1 minute")
    @Max(value = 600, message = "Duration must not exceed 600 minutes")
    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @NotNull(message = "Opening date and time is required")
    @Column(name = "open_at", nullable = false)
    private OffsetDateTime openAt;

    @NotNull(message = "Closing date and time is required")
    @Column(name = "close_at", nullable = false)
    private OffsetDateTime closeAt;

    @NotNull(message = "Total marks is required")
    @DecimalMin(value = "0.01", message = "Total marks must be greater than zero")
    @Column(name = "total_marks", nullable = false, precision = 10, scale = 2)
    private BigDecimal totalMarks;

    @NotNull(message = "Default marks per question is required")
    @DecimalMin(value = "0.01", message = "Default marks per question must be greater than zero")
    @Column(name = "default_marks_per_question", nullable = false, precision = 10, scale = 2)
    private BigDecimal defaultMarksPerQuestion;

    @NotNull(message = "Qualifying mark is required")
    @DecimalMin(value = "0.00", message = "Qualifying mark cannot be negative")
    @Column(name = "qualifying_mark", nullable = false, precision = 10, scale = 2)
    private BigDecimal qualifyingMark = BigDecimal.ZERO;

    @Column(name = "negative_marking_enabled", nullable = false)
    private boolean negativeMarkingEnabled = false;

    @NotNull(message = "Default negative marks is required")
    @DecimalMin(value = "0.00", message = "Default negative marks cannot be negative")
    @Column(name = "default_negative_marks", nullable = false, precision = 10, scale = 2)
    private BigDecimal defaultNegativeMarks = BigDecimal.ZERO;

    @Min(value = 1, message = "Maximum attempts must be at least 1")
    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts = 1;

    @Column(name = "randomize_questions", nullable = false)
    private boolean randomizeQuestions = true;

    @Column(name = "randomize_options", nullable = false)
    private boolean randomizeOptions = true;

    @Column(name = "zero_for_unanswered", nullable = false)
    private boolean zeroForUnanswered = true;

    @Column(name = "results_visible_immediately", nullable = false)
    private boolean resultsVisibleImmediately = false;

    @Column(name = "results_published", nullable = false)
    private boolean resultsPublished = false;

    @Column(name = "results_published_at")
    private OffsetDateTime resultsPublishedAt;

    @Column(name = "fullscreen_required", nullable = false)
    private boolean fullscreenRequired = true;

    @Column(name = "tab_switch_warnings_enabled", nullable = false)
    private boolean tabSwitchWarningsEnabled = true;

    @Min(value = 0, message = "Maximum permitted violations cannot be negative")
    @Max(value = 100, message = "Maximum permitted violations must not exceed 100")
    @Column(name = "max_permitted_violations", nullable = false)
    private int maxPermittedViolations = 5;

    @NotNull(message = "Violation response policy is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "violation_response_policy", nullable = false, length = 32)
    private ExamViolationPolicy violationResponsePolicy = ExamViolationPolicy.FLAG_FOR_REVIEW;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_admin_id")
    private Admin createdByAdmin;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_admin_id")
    private Admin updatedByAdmin;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public Quiz() {
    }

    @AssertTrue(message = "Quiz closeAt must be strictly after openAt")
    public boolean isValidAvailabilityWindow() {
        return openAt == null || closeAt == null || closeAt.isAfter(openAt);
    }

    @AssertTrue(message = "Qualifying mark cannot exceed total marks")
    public boolean isValidQualifyingMark() {
        return qualifyingMark == null || totalMarks == null || qualifyingMark.compareTo(totalMarks) <= 0;
    }

    @AssertTrue(message = "Default negative marks must be zero when negative marking is disabled")
    public boolean isValidNegativeMarkingConfig() {
        if (defaultNegativeMarks == null) {
            return true;
        }
        return negativeMarkingEnabled || defaultNegativeMarks.compareTo(BigDecimal.ZERO) == 0;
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

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getInstructions() {
        return instructions;
    }

    public void setInstructions(String instructions) {
        this.instructions = instructions;
    }

    public QuizStatus getStatus() {
        return status;
    }

    public void setStatus(QuizStatus status) {
        this.status = status;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public void setDurationMinutes(int durationMinutes) {
        this.durationMinutes = durationMinutes;
    }

    public OffsetDateTime getOpenAt() {
        return openAt;
    }

    public void setOpenAt(OffsetDateTime openAt) {
        this.openAt = openAt;
    }

    public OffsetDateTime getCloseAt() {
        return closeAt;
    }

    public void setCloseAt(OffsetDateTime closeAt) {
        this.closeAt = closeAt;
    }

    public BigDecimal getTotalMarks() {
        return totalMarks;
    }

    public void setTotalMarks(BigDecimal totalMarks) {
        this.totalMarks = totalMarks;
    }

    public BigDecimal getDefaultMarksPerQuestion() {
        return defaultMarksPerQuestion;
    }

    public void setDefaultMarksPerQuestion(BigDecimal defaultMarksPerQuestion) {
        this.defaultMarksPerQuestion = defaultMarksPerQuestion;
    }

    public BigDecimal getQualifyingMark() {
        return qualifyingMark;
    }

    public void setQualifyingMark(BigDecimal qualifyingMark) {
        this.qualifyingMark = qualifyingMark;
    }

    public boolean isNegativeMarkingEnabled() {
        return negativeMarkingEnabled;
    }

    public void setNegativeMarkingEnabled(boolean negativeMarkingEnabled) {
        this.negativeMarkingEnabled = negativeMarkingEnabled;
    }

    public BigDecimal getDefaultNegativeMarks() {
        return defaultNegativeMarks;
    }

    public void setDefaultNegativeMarks(BigDecimal defaultNegativeMarks) {
        this.defaultNegativeMarks = defaultNegativeMarks;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public void setMaxAttempts(int maxAttempts) {
        this.maxAttempts = maxAttempts;
    }

    public boolean isRandomizeQuestions() {
        return randomizeQuestions;
    }

    public void setRandomizeQuestions(boolean randomizeQuestions) {
        this.randomizeQuestions = randomizeQuestions;
    }

    public boolean isRandomizeOptions() {
        return randomizeOptions;
    }

    public void setRandomizeOptions(boolean randomizeOptions) {
        this.randomizeOptions = randomizeOptions;
    }

    public boolean isZeroForUnanswered() {
        return zeroForUnanswered;
    }

    public void setZeroForUnanswered(boolean zeroForUnanswered) {
        this.zeroForUnanswered = zeroForUnanswered;
    }

    public boolean isResultsVisibleImmediately() {
        return resultsVisibleImmediately;
    }

    public void setResultsVisibleImmediately(boolean resultsVisibleImmediately) {
        this.resultsVisibleImmediately = resultsVisibleImmediately;
    }

    public boolean isResultsPublished() {
        return resultsPublished;
    }

    public void setResultsPublished(boolean resultsPublished) {
        this.resultsPublished = resultsPublished;
    }

    public OffsetDateTime getResultsPublishedAt() {
        return resultsPublishedAt;
    }

    public void setResultsPublishedAt(OffsetDateTime resultsPublishedAt) {
        this.resultsPublishedAt = resultsPublishedAt;
    }

    public boolean isFullscreenRequired() {
        return fullscreenRequired;
    }

    public void setFullscreenRequired(boolean fullscreenRequired) {
        this.fullscreenRequired = fullscreenRequired;
    }

    public boolean isTabSwitchWarningsEnabled() {
        return tabSwitchWarningsEnabled;
    }

    public void setTabSwitchWarningsEnabled(boolean tabSwitchWarningsEnabled) {
        this.tabSwitchWarningsEnabled = tabSwitchWarningsEnabled;
    }

    public int getMaxPermittedViolations() {
        return maxPermittedViolations;
    }

    public void setMaxPermittedViolations(int maxPermittedViolations) {
        this.maxPermittedViolations = maxPermittedViolations;
    }

    public ExamViolationPolicy getViolationResponsePolicy() {
        return violationResponsePolicy;
    }

    public void setViolationResponsePolicy(ExamViolationPolicy violationResponsePolicy) {
        this.violationResponsePolicy = violationResponsePolicy;
    }

    public Admin getCreatedByAdmin() {
        return createdByAdmin;
    }

    public void setCreatedByAdmin(Admin createdByAdmin) {
        this.createdByAdmin = createdByAdmin;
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
        if (!(o instanceof Quiz other)) {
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
        return "Quiz{"
            + "id=" + id
            + ", title='" + title + '\''
            + ", status=" + status
            + ", durationMinutes=" + durationMinutes
            + ", openAt=" + openAt
            + ", closeAt=" + closeAt
            + '}';
    }
}
