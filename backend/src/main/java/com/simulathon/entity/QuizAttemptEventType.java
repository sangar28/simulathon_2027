package com.simulathon.entity;

public enum QuizAttemptEventType {
    ATTEMPT_STARTED,
    ANSWER_SAVED,
    ATTEMPT_SUBMITTED,
    ATTEMPT_AUTO_SUBMITTED,
    TAB_HIDDEN,
    TAB_SWITCH,
    WINDOW_BLUR,
    FULLSCREEN_EXIT,
    FULLSCREEN_REENTER,
    COPY_ATTEMPT,
    PASTE_ATTEMPT,
    CONTEXT_MENU_ATTEMPT,
    EXAM_PAUSED_THRESHOLD,
    SHORTCUT_ATTEMPT,
    SUSPICIOUS_REQUEST_PATTERN,
    RATE_LIMIT_TRIGGERED,
    OTHER;

    public boolean isSuspiciousSignal() {
        return switch (this) {
            case TAB_HIDDEN,
                 TAB_SWITCH,
                 WINDOW_BLUR,
                 FULLSCREEN_EXIT,
                 COPY_ATTEMPT,
                 PASTE_ATTEMPT,
                 CONTEXT_MENU_ATTEMPT,
                 SHORTCUT_ATTEMPT,
                 SUSPICIOUS_REQUEST_PATTERN,
                 RATE_LIMIT_TRIGGERED -> true;
            default -> false;
        };
    }

    public boolean isClientSecurityReportable() {
        return switch (this) {
            case TAB_HIDDEN,
                 TAB_SWITCH,
                 WINDOW_BLUR,
                 FULLSCREEN_EXIT,
                 FULLSCREEN_REENTER,
                 COPY_ATTEMPT,
                 PASTE_ATTEMPT,
                 CONTEXT_MENU_ATTEMPT,
                 SHORTCUT_ATTEMPT,
                 EXAM_PAUSED_THRESHOLD,
                 OTHER -> true;
            default -> false;
        };
    }

    public boolean isAdminSecurityTimelineSignal() {
        return switch (this) {
            case TAB_HIDDEN,
                 TAB_SWITCH,
                 WINDOW_BLUR,
                 FULLSCREEN_EXIT,
                 FULLSCREEN_REENTER,
                 COPY_ATTEMPT,
                 PASTE_ATTEMPT,
                 CONTEXT_MENU_ATTEMPT,
                 SHORTCUT_ATTEMPT,
                 EXAM_PAUSED_THRESHOLD,
                 SUSPICIOUS_REQUEST_PATTERN,
                 RATE_LIMIT_TRIGGERED -> true;
            default -> false;
        };
    }
}
