package com.simulathon.entity;

/**
 * Per-quiz administrative response policy when browser-level examination
 * security warnings reach the configured violation threshold.
 */
public enum ExamViolationPolicy {
    WARN_ONLY,
    FLAG_FOR_REVIEW,
    PAUSE_ON_THRESHOLD,
    AUTO_SUBMIT
}
