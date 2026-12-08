package com.simulathon.entity;

public enum QuizAttemptStatus {
    IN_PROGRESS,
    SUBMITTED,
    AUTO_SUBMITTED,
    EXPIRED,
    CANCELLED;

    public boolean isCompleted() {
        return this == SUBMITTED || this == AUTO_SUBMITTED || this == EXPIRED;
    }
}
