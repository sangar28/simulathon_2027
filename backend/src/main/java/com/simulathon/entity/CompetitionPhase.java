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
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
    name = "competition_phases",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_competition_phases_code", columnNames = "phase_code"),
        @UniqueConstraint(name = "uk_competition_phases_display_order", columnNames = "display_order")
    }
)
public class CompetitionPhase {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull(message = "Phase code is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "phase_code", nullable = false, length = 32)
    private PhaseCode phaseCode;

    @Positive(message = "Display order must be positive")
    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @NotBlank(message = "Phase title is required")
    @Size(max = 150, message = "Phase title must not exceed 150 characters")
    @Column(name = "title", nullable = false, length = 150)
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "instructions", columnDefinition = "TEXT")
    private String instructions;

    @NotBlank(message = "Timezone is required")
    @Size(max = 64, message = "Timezone must not exceed 64 characters")
    @Column(name = "timezone", nullable = false, length = 64)
    private String timezone = "Asia/Kolkata";

    @Column(name = "start_at")
    private OffsetDateTime startAt;

    @Column(name = "end_at")
    private OffsetDateTime endAt;

    @NotNull(message = "Phase status is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private PhaseStatus status = PhaseStatus.DRAFT;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    @Size(max = 200, message = "Problem statement title must not exceed 200 characters")
    @Column(name = "problem_statement_title", length = 200)
    private String problemStatementTitle;

    @Column(name = "problem_statement_content", columnDefinition = "TEXT")
    private String problemStatementContent;

    @Column(name = "problem_statement_published_at")
    private OffsetDateTime problemStatementPublishedAt;

    @Column(name = "submission_open_at")
    private OffsetDateTime submissionOpenAt;

    @Column(name = "submission_deadline_at")
    private OffsetDateTime submissionDeadlineAt;

    @Column(name = "event_date")
    private LocalDate eventDate;

    @Column(name = "reporting_time")
    private LocalTime reportingTime;

    @Column(name = "event_start_time")
    private LocalTime eventStartTime;

    @Column(name = "event_end_time")
    private LocalTime eventEndTime;

    @Size(max = 255, message = "Venue must not exceed 255 characters")
    @Column(name = "venue", length = 255)
    private String venue;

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

    public CompetitionPhase() {
    }

    @AssertTrue(message = "Phase endAt must be strictly after startAt")
    public boolean isValidPhaseWindow() {
        return startAt == null || endAt == null || endAt.isAfter(startAt);
    }

    @AssertTrue(message = "Submission deadlineAt must be strictly after submissionOpenAt")
    public boolean isValidSubmissionWindow() {
        return submissionOpenAt == null || submissionDeadlineAt == null || submissionDeadlineAt.isAfter(submissionOpenAt);
    }

    @AssertTrue(message = "Offline event endTime must be strictly after eventStartTime")
    public boolean isValidEventTimes() {
        return eventStartTime == null || eventEndTime == null || eventEndTime.isAfter(eventStartTime);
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

    public PhaseCode getPhaseCode() {
        return phaseCode;
    }

    public void setPhaseCode(PhaseCode phaseCode) {
        this.phaseCode = phaseCode;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }

    public void setDisplayOrder(int displayOrder) {
        this.displayOrder = displayOrder;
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

    public String getTimezone() {
        return timezone;
    }

    public void setTimezone(String timezone) {
        this.timezone = timezone;
    }

    public OffsetDateTime getStartAt() {
        return startAt;
    }

    public void setStartAt(OffsetDateTime startAt) {
        this.startAt = startAt;
    }

    public OffsetDateTime getEndAt() {
        return endAt;
    }

    public void setEndAt(OffsetDateTime endAt) {
        this.endAt = endAt;
    }

    public PhaseStatus getStatus() {
        return status;
    }

    public void setStatus(PhaseStatus status) {
        this.status = status;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getProblemStatementTitle() {
        return problemStatementTitle;
    }

    public void setProblemStatementTitle(String problemStatementTitle) {
        this.problemStatementTitle = problemStatementTitle;
    }

    public String getProblemStatementContent() {
        return problemStatementContent;
    }

    public void setProblemStatementContent(String problemStatementContent) {
        this.problemStatementContent = problemStatementContent;
    }

    public OffsetDateTime getProblemStatementPublishedAt() {
        return problemStatementPublishedAt;
    }

    public void setProblemStatementPublishedAt(OffsetDateTime problemStatementPublishedAt) {
        this.problemStatementPublishedAt = problemStatementPublishedAt;
    }

    public OffsetDateTime getSubmissionOpenAt() {
        return submissionOpenAt;
    }

    public void setSubmissionOpenAt(OffsetDateTime submissionOpenAt) {
        this.submissionOpenAt = submissionOpenAt;
    }

    public OffsetDateTime getSubmissionDeadlineAt() {
        return submissionDeadlineAt;
    }

    public void setSubmissionDeadlineAt(OffsetDateTime submissionDeadlineAt) {
        this.submissionDeadlineAt = submissionDeadlineAt;
    }

    public LocalDate getEventDate() {
        return eventDate;
    }

    public void setEventDate(LocalDate eventDate) {
        this.eventDate = eventDate;
    }

    public LocalTime getReportingTime() {
        return reportingTime;
    }

    public void setReportingTime(LocalTime reportingTime) {
        this.reportingTime = reportingTime;
    }

    public LocalTime getEventStartTime() {
        return eventStartTime;
    }

    public void setEventStartTime(LocalTime eventStartTime) {
        this.eventStartTime = eventStartTime;
    }

    public LocalTime getEventEndTime() {
        return eventEndTime;
    }

    public void setEventEndTime(LocalTime eventEndTime) {
        this.eventEndTime = eventEndTime;
    }

    public String getVenue() {
        return venue;
    }

    public void setVenue(String venue) {
        this.venue = venue;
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
        if (!(o instanceof CompetitionPhase other)) {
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
        return "CompetitionPhase{"
            + "id=" + id
            + ", phaseCode=" + phaseCode
            + ", displayOrder=" + displayOrder
            + ", title='" + title + '\''
            + ", status=" + status
            + ", enabled=" + enabled
            + '}';
    }
}
