package com.simulathon.entity;

public enum TeamPhaseEligibilityStatus {
    NOT_ELIGIBLE,
    ELIGIBLE,
    IN_PROGRESS,
    SUBMITTED,
    SHORTLISTED,
    REJECTED,
    FINALIST,
    WINNER;

    public boolean canParticipateInPhase() {
        return this != NOT_ELIGIBLE && this != REJECTED;
    }
}
