package com.simulathon.entity;

public enum QuizAttemptEventType {
    ATTEMPT_STARTED,
    ANSWER_SAVED,
    ATTEMPT_SUBMITTED,
    ATTEMPT_AUTO_SUBMITTED,
    TAB_HIDDEN,
    WINDOW_BLUR,
    FULLSCREEN_EXIT,
    COPY_ATTEMPT,
    PASTE_ATTEMPT,
    SUSPICIOUS_REQUEST_PATTERN,
    RATE_LIMIT_TRIGGERED,
    OTHER;

    public boolean isSuspiciousSignal() {
        return switch (this) {
            case TAB_HIDDEN,
                 WINDOW_BLUR,
                 FULLSCREEN_EXIT,
                 COPY_ATTEMPT,
                 PASTE_ATTEMPT,
                 SUSPICIOUS_REQUEST_PATTERN,
                 RATE_LIMIT_TRIGGERED -> true;
            default -> false;
        };
    }
}
