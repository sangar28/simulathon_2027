-- THIRAN 2027 - SIMULATHON
-- Additive, backward-compatible examination-security policy and monitoring extensions.

ALTER TABLE quizzes
    ADD COLUMN fullscreen_required BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN tab_switch_warnings_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN max_permitted_violations INT NOT NULL DEFAULT 5,
    ADD COLUMN violation_response_policy VARCHAR(32) NOT NULL DEFAULT 'FLAG_FOR_REVIEW';

ALTER TABLE quizzes
    ADD CONSTRAINT chk_quizzes_max_permitted_violations CHECK (
        max_permitted_violations >= 0 AND max_permitted_violations <= 100
    ),
    ADD CONSTRAINT chk_quizzes_violation_response_policy CHECK (
        violation_response_policy IN ('WARN_ONLY', 'FLAG_FOR_REVIEW', 'PAUSE_ON_THRESHOLD', 'AUTO_SUBMIT')
    );

ALTER TABLE quiz_attempts
    ADD COLUMN flagged_for_review BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN review_flag_reason VARCHAR(255),
    ADD COLUMN tab_switch_count INT NOT NULL DEFAULT 0,
    ADD COLUMN fullscreen_exit_count INT NOT NULL DEFAULT 0;

ALTER TABLE quiz_attempts
    ADD CONSTRAINT chk_quiz_attempts_security_counts CHECK (
        tab_switch_count >= 0 AND fullscreen_exit_count >= 0
    );

ALTER TABLE quiz_attempt_events
    DROP CONSTRAINT chk_quiz_attempt_events_type;

ALTER TABLE quiz_attempt_events
    ADD CONSTRAINT chk_quiz_attempt_events_type CHECK (
        event_type IN (
            'ATTEMPT_STARTED',
            'ANSWER_SAVED',
            'ATTEMPT_SUBMITTED',
            'ATTEMPT_AUTO_SUBMITTED',
            'TAB_HIDDEN',
            'TAB_SWITCH',
            'WINDOW_BLUR',
            'FULLSCREEN_EXIT',
            'FULLSCREEN_REENTER',
            'COPY_ATTEMPT',
            'PASTE_ATTEMPT',
            'CONTEXT_MENU_ATTEMPT',
            'EXAM_PAUSED_THRESHOLD',
            'SHORTCUT_ATTEMPT',
            'SUSPICIOUS_REQUEST_PATTERN',
            'RATE_LIMIT_TRIGGERED',
            'OTHER'
        )
    );
