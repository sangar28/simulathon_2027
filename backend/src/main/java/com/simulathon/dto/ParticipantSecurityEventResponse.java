package com.simulathon.dto;

import com.simulathon.entity.ExamViolationPolicy;
import com.simulathon.entity.QuizAttemptEventType;
import com.simulathon.entity.QuizAttemptStatus;
import com.simulathon.entity.QuizEventSeverity;
import java.time.OffsetDateTime;

/**
 * Authoritative server response after recording (or deduplicating) a client examination signal.
 */
public record ParticipantSecurityEventResponse(
    boolean recorded,
    QuizAttemptEventType eventType,
    QuizEventSeverity severity,
    int violationCount,
    int tabSwitchCount,
    int fullscreenExitCount,
    int maxPermittedViolations,
    ExamViolationPolicy violationResponsePolicy,
    boolean flaggedForReview,
    boolean thresholdReached,
    QuizAttemptStatus attemptStatus,
    boolean autoSubmitted,
    OffsetDateTime serverTime,
    String warningMessage
) {
}
