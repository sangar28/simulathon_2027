-- THIRAN 2027 - SIMULATHON
-- Milestone 1A: Competition phases (Rounds 1-3), Round 1 secure MCQ quiz engine,
-- attempt tracking, anti-cheating audit events, team scoring, manual shortlisting,
-- and Round 2 / Round 3 submission & evaluation foundations.

-- 1. Competition phases (admin-controlled independent scheduling for ROUND_1, ROUND_2, ROUND_3)
CREATE TABLE competition_phases (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    phase_code VARCHAR(32) NOT NULL,
    display_order INT NOT NULL,
    title VARCHAR(150) NOT NULL,
    description TEXT,
    instructions TEXT,
    timezone VARCHAR(64) NOT NULL DEFAULT 'Asia/Kolkata',
    start_at TIMESTAMPTZ,
    end_at TIMESTAMPTZ,
    status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    problem_statement_title VARCHAR(200),
    problem_statement_content TEXT,
    problem_statement_published_at TIMESTAMPTZ,
    submission_open_at TIMESTAMPTZ,
    submission_deadline_at TIMESTAMPTZ,
    event_date DATE,
    reporting_time TIME,
    event_start_time TIME,
    event_end_time TIME,
    venue VARCHAR(255),
    created_by_admin_id UUID,
    updated_by_admin_id UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_competition_phases_code UNIQUE (phase_code),
    CONSTRAINT uk_competition_phases_display_order UNIQUE (display_order),
    CONSTRAINT fk_competition_phases_created_by FOREIGN KEY (created_by_admin_id) REFERENCES admins (id) ON DELETE RESTRICT,
    CONSTRAINT fk_competition_phases_updated_by FOREIGN KEY (updated_by_admin_id) REFERENCES admins (id) ON DELETE RESTRICT,
    CONSTRAINT chk_competition_phases_code CHECK (phase_code IN ('ROUND_1', 'ROUND_2', 'ROUND_3')),
    CONSTRAINT chk_competition_phases_display_order CHECK (display_order > 0),
    CONSTRAINT chk_competition_phases_status CHECK (status IN ('DRAFT', 'SCHEDULED', 'OPEN', 'CLOSED')),
    CONSTRAINT chk_competition_phases_title_not_blank CHECK (char_length(btrim(title)) > 0),
    CONSTRAINT chk_competition_phases_timezone_not_blank CHECK (char_length(btrim(timezone)) > 0),
    CONSTRAINT chk_competition_phases_window CHECK (start_at IS NULL OR end_at IS NULL OR end_at > start_at),
    CONSTRAINT chk_competition_phases_submission_window CHECK (
        submission_open_at IS NULL OR submission_deadline_at IS NULL OR submission_deadline_at > submission_open_at
    ),
    CONSTRAINT chk_competition_phases_event_times CHECK (
        event_start_time IS NULL OR event_end_time IS NULL OR event_end_time > event_start_time
    )
);

CREATE INDEX idx_competition_phases_status_enabled
    ON competition_phases (status, enabled);

-- 2. Round 1 quiz configuration (quiz duration is independent from open_at/close_at availability window)
CREATE TABLE quizzes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    phase_id UUID NOT NULL,
    title VARCHAR(200) NOT NULL,
    description TEXT,
    instructions TEXT,
    status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    duration_minutes INT NOT NULL,
    open_at TIMESTAMPTZ NOT NULL,
    close_at TIMESTAMPTZ NOT NULL,
    total_marks NUMERIC(10, 2) NOT NULL,
    default_marks_per_question NUMERIC(10, 2) NOT NULL,
    qualifying_mark NUMERIC(10, 2) NOT NULL DEFAULT 0,
    negative_marking_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    default_negative_marks NUMERIC(10, 2) NOT NULL DEFAULT 0,
    max_attempts INT NOT NULL DEFAULT 1,
    randomize_questions BOOLEAN NOT NULL DEFAULT TRUE,
    randomize_options BOOLEAN NOT NULL DEFAULT TRUE,
    zero_for_unanswered BOOLEAN NOT NULL DEFAULT TRUE,
    results_visible_immediately BOOLEAN NOT NULL DEFAULT FALSE,
    results_published BOOLEAN NOT NULL DEFAULT FALSE,
    results_published_at TIMESTAMPTZ,
    created_by_admin_id UUID,
    updated_by_admin_id UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_quizzes_phase FOREIGN KEY (phase_id) REFERENCES competition_phases (id) ON DELETE RESTRICT,
    CONSTRAINT fk_quizzes_created_by FOREIGN KEY (created_by_admin_id) REFERENCES admins (id) ON DELETE RESTRICT,
    CONSTRAINT fk_quizzes_updated_by FOREIGN KEY (updated_by_admin_id) REFERENCES admins (id) ON DELETE RESTRICT,
    CONSTRAINT chk_quizzes_title_not_blank CHECK (char_length(btrim(title)) > 0),
    CONSTRAINT chk_quizzes_status CHECK (status IN ('DRAFT', 'SCHEDULED', 'OPEN', 'CLOSED', 'ARCHIVED')),
    CONSTRAINT chk_quizzes_duration CHECK (duration_minutes > 0 AND duration_minutes <= 600),
    CONSTRAINT chk_quizzes_window CHECK (close_at > open_at),
    CONSTRAINT chk_quizzes_total_marks CHECK (total_marks > 0),
    CONSTRAINT chk_quizzes_default_marks CHECK (default_marks_per_question > 0),
    CONSTRAINT chk_quizzes_qualifying_mark CHECK (qualifying_mark >= 0 AND qualifying_mark <= total_marks),
    CONSTRAINT chk_quizzes_negative_marks CHECK (
        default_negative_marks >= 0
        AND (negative_marking_enabled = TRUE OR default_negative_marks = 0)
    ),
    CONSTRAINT chk_quizzes_max_attempts CHECK (max_attempts >= 1)
);

CREATE INDEX idx_quizzes_phase_id
    ON quizzes (phase_id);

CREATE INDEX idx_quizzes_status_window
    ON quizzes (status, open_at, close_at);

-- 3. Excel (.xlsx) question import audit trail (metadata & preview only; no workbook BLOB storage)
CREATE TABLE quiz_imports (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    quiz_id UUID NOT NULL,
    uploaded_by_admin_id UUID NOT NULL,
    confirmed_by_admin_id UUID,
    original_filename VARCHAR(255) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    file_sha256 VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'UPLOADED',
    total_rows INT NOT NULL DEFAULT 0,
    valid_rows INT NOT NULL DEFAULT 0,
    invalid_rows INT NOT NULL DEFAULT 0,
    imported_count INT NOT NULL DEFAULT 0,
    validation_errors_json TEXT,
    preview_payload_json TEXT,
    confirmed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_quiz_imports_quiz FOREIGN KEY (quiz_id) REFERENCES quizzes (id) ON DELETE RESTRICT,
    CONSTRAINT fk_quiz_imports_uploaded_by FOREIGN KEY (uploaded_by_admin_id) REFERENCES admins (id) ON DELETE RESTRICT,
    CONSTRAINT fk_quiz_imports_confirmed_by FOREIGN KEY (confirmed_by_admin_id) REFERENCES admins (id) ON DELETE RESTRICT,
    CONSTRAINT chk_quiz_imports_filename_not_blank CHECK (char_length(btrim(original_filename)) > 0),
    CONSTRAINT chk_quiz_imports_content_type_not_blank CHECK (char_length(btrim(content_type)) > 0),
    CONSTRAINT chk_quiz_imports_file_size CHECK (file_size_bytes > 0),
    CONSTRAINT chk_quiz_imports_sha256_length CHECK (char_length(btrim(file_sha256)) = 64),
    CONSTRAINT chk_quiz_imports_status CHECK (
        status IN ('UPLOADED', 'VALIDATED', 'VALIDATION_FAILED', 'IMPORTED', 'CANCELLED', 'FAILED')
    ),
    CONSTRAINT chk_quiz_imports_row_counts CHECK (
        total_rows >= 0
        AND valid_rows >= 0
        AND invalid_rows >= 0
        AND imported_count >= 0
        AND (valid_rows + invalid_rows) <= total_rows
    )
);

CREATE INDEX idx_quiz_imports_quiz_id
    ON quiz_imports (quiz_id, created_at);

-- 4. Normalized MCQ questions belonging to a quiz
CREATE TABLE quiz_questions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    quiz_id UUID NOT NULL,
    import_id UUID,
    question_order INT NOT NULL,
    category VARCHAR(100),
    question_type VARCHAR(32) NOT NULL DEFAULT 'SINGLE_CHOICE',
    question_text TEXT NOT NULL,
    question_hash VARCHAR(64) NOT NULL,
    marks NUMERIC(10, 2) NOT NULL,
    negative_marks NUMERIC(10, 2) NOT NULL DEFAULT 0,
    explanation TEXT,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_quiz_questions_quiz FOREIGN KEY (quiz_id) REFERENCES quizzes (id) ON DELETE RESTRICT,
    CONSTRAINT fk_quiz_questions_import FOREIGN KEY (import_id) REFERENCES quiz_imports (id) ON DELETE SET NULL,
    CONSTRAINT uk_quiz_questions_quiz_order UNIQUE (quiz_id, question_order),
    CONSTRAINT uk_quiz_questions_quiz_hash UNIQUE (quiz_id, question_hash),
    CONSTRAINT chk_quiz_questions_order CHECK (question_order > 0),
    CONSTRAINT chk_quiz_questions_type CHECK (question_type IN ('SINGLE_CHOICE')),
    CONSTRAINT chk_quiz_questions_text_not_blank CHECK (char_length(btrim(question_text)) > 0),
    CONSTRAINT chk_quiz_questions_hash_length CHECK (char_length(btrim(question_hash)) = 64),
    CONSTRAINT chk_quiz_questions_marks CHECK (marks > 0),
    CONSTRAINT chk_quiz_questions_negative_marks CHECK (negative_marks >= 0)
);

CREATE INDEX idx_quiz_questions_quiz_active_order
    ON quiz_questions (quiz_id, active, question_order);

-- 5. Answer options (A, B, C, D) with DB-enforced single correct option per question
CREATE TABLE quiz_question_options (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    question_id UUID NOT NULL,
    option_label VARCHAR(4) NOT NULL,
    option_order INT NOT NULL,
    option_text TEXT NOT NULL,
    is_correct BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_quiz_question_options_question FOREIGN KEY (question_id) REFERENCES quiz_questions (id) ON DELETE CASCADE,
    CONSTRAINT uk_quiz_question_options_label UNIQUE (question_id, option_label),
    CONSTRAINT uk_quiz_question_options_order UNIQUE (question_id, option_order),
    CONSTRAINT chk_quiz_question_options_label CHECK (option_label IN ('A', 'B', 'C', 'D')),
    CONSTRAINT chk_quiz_question_options_order CHECK (option_order BETWEEN 1 AND 4),
    CONSTRAINT chk_quiz_question_options_text_not_blank CHECK (char_length(btrim(option_text)) > 0)
);

CREATE UNIQUE INDEX uk_quiz_question_options_one_correct
    ON quiz_question_options (question_id)
    WHERE is_correct = TRUE;

-- 6. Individual participant quiz attempts (server-authoritative timer & attempt limit)
CREATE TABLE quiz_attempts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    quiz_id UUID NOT NULL,
    participant_id UUID NOT NULL,
    team_id UUID NOT NULL,
    attempt_number INT NOT NULL DEFAULT 1,
    status VARCHAR(32) NOT NULL DEFAULT 'IN_PROGRESS',
    started_at TIMESTAMPTZ NOT NULL,
    duration_minutes_snapshot INT NOT NULL,
    deadline_at TIMESTAMPTZ NOT NULL,
    submitted_at TIMESTAMPTZ,
    auto_submitted BOOLEAN NOT NULL DEFAULT FALSE,
    question_order_seed BIGINT NOT NULL DEFAULT 0,
    total_questions INT NOT NULL DEFAULT 0,
    answered_count INT NOT NULL DEFAULT 0,
    correct_count INT NOT NULL DEFAULT 0,
    wrong_count INT NOT NULL DEFAULT 0,
    score NUMERIC(10, 2) NOT NULL DEFAULT 0,
    max_possible_score NUMERIC(10, 2) NOT NULL DEFAULT 0,
    start_ip VARCHAR(64),
    start_user_agent VARCHAR(512),
    last_ip VARCHAR(64),
    suspicious_event_count INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_quiz_attempts_quiz FOREIGN KEY (quiz_id) REFERENCES quizzes (id) ON DELETE RESTRICT,
    CONSTRAINT fk_quiz_attempts_participant FOREIGN KEY (participant_id) REFERENCES participants (id) ON DELETE RESTRICT,
    CONSTRAINT fk_quiz_attempts_team FOREIGN KEY (team_id) REFERENCES teams (id) ON DELETE RESTRICT,
    CONSTRAINT uk_quiz_attempts_participant_number UNIQUE (quiz_id, participant_id, attempt_number),
    CONSTRAINT chk_quiz_attempts_number CHECK (attempt_number >= 1),
    CONSTRAINT chk_quiz_attempts_status CHECK (
        status IN ('IN_PROGRESS', 'SUBMITTED', 'AUTO_SUBMITTED', 'EXPIRED', 'CANCELLED')
    ),
    CONSTRAINT chk_quiz_attempts_duration_snapshot CHECK (duration_minutes_snapshot > 0),
    CONSTRAINT chk_quiz_attempts_deadline CHECK (deadline_at > started_at),
    CONSTRAINT chk_quiz_attempts_counts CHECK (
        total_questions >= 0
        AND answered_count >= 0
        AND correct_count >= 0
        AND wrong_count >= 0
        AND max_possible_score >= 0
        AND suspicious_event_count >= 0
    )
);

CREATE UNIQUE INDEX uk_quiz_attempts_one_active_per_participant
    ON quiz_attempts (quiz_id, participant_id)
    WHERE status = 'IN_PROGRESS';

CREATE INDEX idx_quiz_attempts_quiz_team
    ON quiz_attempts (quiz_id, team_id, status);

CREATE INDEX idx_quiz_attempts_deadline_in_progress
    ON quiz_attempts (status, deadline_at);

-- 7. Per-attempt randomized question presentation and selected participant answer
CREATE TABLE quiz_attempt_answers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    attempt_id UUID NOT NULL,
    question_id UUID NOT NULL,
    display_order INT NOT NULL,
    option_order VARCHAR(32) NOT NULL DEFAULT 'A,B,C,D',
    selected_option_id UUID,
    selected_option_label VARCHAR(4),
    is_correct BOOLEAN,
    marks_awarded NUMERIC(10, 2) NOT NULL DEFAULT 0,
    answered_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_quiz_attempt_answers_attempt FOREIGN KEY (attempt_id) REFERENCES quiz_attempts (id) ON DELETE CASCADE,
    CONSTRAINT fk_quiz_attempt_answers_question FOREIGN KEY (question_id) REFERENCES quiz_questions (id) ON DELETE RESTRICT,
    CONSTRAINT fk_quiz_attempt_answers_option FOREIGN KEY (selected_option_id) REFERENCES quiz_question_options (id) ON DELETE RESTRICT,
    CONSTRAINT uk_quiz_attempt_answers_attempt_question UNIQUE (attempt_id, question_id),
    CONSTRAINT uk_quiz_attempt_answers_attempt_order UNIQUE (attempt_id, display_order),
    CONSTRAINT chk_quiz_attempt_answers_display_order CHECK (display_order > 0),
    CONSTRAINT chk_quiz_attempt_answers_selected_label CHECK (
        selected_option_label IS NULL OR selected_option_label IN ('A', 'B', 'C', 'D')
    ),
    CONSTRAINT chk_quiz_attempt_answers_option_order_not_blank CHECK (char_length(btrim(option_order)) > 0)
);

CREATE INDEX idx_quiz_attempt_answers_attempt_order
    ON quiz_attempt_answers (attempt_id, display_order);

-- 8. Anti-cheating signals & lifecycle audit events (informational for admin review; never auto-disqualifies)
CREATE TABLE quiz_attempt_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    attempt_id UUID NOT NULL,
    participant_id UUID NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    severity VARCHAR(16) NOT NULL DEFAULT 'INFO',
    event_details TEXT,
    ip_address VARCHAR(64),
    user_agent VARCHAR(512),
    client_timestamp TIMESTAMPTZ,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_quiz_attempt_events_attempt FOREIGN KEY (attempt_id) REFERENCES quiz_attempts (id) ON DELETE CASCADE,
    CONSTRAINT fk_quiz_attempt_events_participant FOREIGN KEY (participant_id) REFERENCES participants (id) ON DELETE RESTRICT,
    CONSTRAINT chk_quiz_attempt_events_type CHECK (
        event_type IN (
            'ATTEMPT_STARTED',
            'ANSWER_SAVED',
            'ATTEMPT_SUBMITTED',
            'ATTEMPT_AUTO_SUBMITTED',
            'TAB_HIDDEN',
            'WINDOW_BLUR',
            'FULLSCREEN_EXIT',
            'COPY_ATTEMPT',
            'PASTE_ATTEMPT',
            'SUSPICIOUS_REQUEST_PATTERN',
            'RATE_LIMIT_TRIGGERED',
            'OTHER'
        )
    ),
    CONSTRAINT chk_quiz_attempt_events_severity CHECK (severity IN ('INFO', 'WARN', 'ALERT'))
);

CREATE INDEX idx_quiz_attempt_events_attempt_occurred
    ON quiz_attempt_events (attempt_id, occurred_at);

CREATE INDEX idx_quiz_attempt_events_participant_occurred
    ON quiz_attempt_events (participant_id, occurred_at);

-- 9. Team aggregate Round 1 quiz scoring (denominator = total registered team members; absent = 0)
CREATE TABLE team_quiz_results (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    quiz_id UUID NOT NULL,
    team_id UUID NOT NULL,
    total_registered_members INT NOT NULL,
    attempted_members_count INT NOT NULL DEFAULT 0,
    completed_attempts_count INT NOT NULL DEFAULT 0,
    absent_members_count INT NOT NULL,
    total_score_sum NUMERIC(12, 2) NOT NULL DEFAULT 0,
    team_average_score NUMERIC(10, 2) NOT NULL DEFAULT 0,
    qualifying_mark_snapshot NUMERIC(10, 2) NOT NULL DEFAULT 0,
    meets_qualifying_mark BOOLEAN NOT NULL DEFAULT FALSE,
    calculated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_team_quiz_results_quiz FOREIGN KEY (quiz_id) REFERENCES quizzes (id) ON DELETE RESTRICT,
    CONSTRAINT fk_team_quiz_results_team FOREIGN KEY (team_id) REFERENCES teams (id) ON DELETE RESTRICT,
    CONSTRAINT uk_team_quiz_results_quiz_team UNIQUE (quiz_id, team_id),
    CONSTRAINT chk_team_quiz_results_counts CHECK (
        total_registered_members > 0
        AND attempted_members_count >= 0
        AND completed_attempts_count >= 0
        AND absent_members_count >= 0
        AND completed_attempts_count <= total_registered_members
        AND (completed_attempts_count + absent_members_count) = total_registered_members
    ),
    CONSTRAINT chk_team_quiz_results_qualifying CHECK (qualifying_mark_snapshot >= 0)
);

CREATE INDEX idx_team_quiz_results_leaderboard
    ON team_quiz_results (quiz_id, team_average_score DESC, total_score_sum DESC);

-- 10. Team-level eligibility and manual shortlisting state per competition phase
CREATE TABLE team_phase_statuses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL,
    phase_id UUID NOT NULL,
    eligibility_status VARCHAR(32) NOT NULL DEFAULT 'ELIGIBLE',
    shortlisted_for_next_round BOOLEAN NOT NULL DEFAULT FALSE,
    evaluation_score NUMERIC(10, 2),
    decided_by_admin_id UUID,
    decided_at TIMESTAMPTZ,
    admin_remarks TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_team_phase_statuses_team FOREIGN KEY (team_id) REFERENCES teams (id) ON DELETE RESTRICT,
    CONSTRAINT fk_team_phase_statuses_phase FOREIGN KEY (phase_id) REFERENCES competition_phases (id) ON DELETE RESTRICT,
    CONSTRAINT fk_team_phase_statuses_admin FOREIGN KEY (decided_by_admin_id) REFERENCES admins (id) ON DELETE RESTRICT,
    CONSTRAINT uk_team_phase_statuses_team_phase UNIQUE (team_id, phase_id),
    CONSTRAINT chk_team_phase_statuses_eligibility CHECK (
        eligibility_status IN (
            'NOT_ELIGIBLE',
            'ELIGIBLE',
            'IN_PROGRESS',
            'SUBMITTED',
            'SHORTLISTED',
            'REJECTED',
            'FINALIST',
            'WINNER'
        )
    )
);

CREATE INDEX idx_team_phase_statuses_phase_eligibility
    ON team_phase_statuses (phase_id, eligibility_status);

-- 11. Audit log of admin manual shortlisting and evaluation decisions
CREATE TABLE phase_shortlist_decisions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_phase_status_id UUID NOT NULL,
    team_id UUID NOT NULL,
    source_phase_id UUID NOT NULL,
    target_phase_id UUID,
    decision VARCHAR(32) NOT NULL,
    previous_status VARCHAR(32),
    new_status VARCHAR(32) NOT NULL,
    reference_score NUMERIC(10, 2),
    qualifying_threshold_snapshot NUMERIC(10, 2),
    remarks TEXT,
    decided_by_admin_id UUID NOT NULL,
    decided_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_phase_shortlist_decisions_status FOREIGN KEY (team_phase_status_id) REFERENCES team_phase_statuses (id) ON DELETE CASCADE,
    CONSTRAINT fk_phase_shortlist_decisions_team FOREIGN KEY (team_id) REFERENCES teams (id) ON DELETE RESTRICT,
    CONSTRAINT fk_phase_shortlist_decisions_source_phase FOREIGN KEY (source_phase_id) REFERENCES competition_phases (id) ON DELETE RESTRICT,
    CONSTRAINT fk_phase_shortlist_decisions_target_phase FOREIGN KEY (target_phase_id) REFERENCES competition_phases (id) ON DELETE RESTRICT,
    CONSTRAINT fk_phase_shortlist_decisions_admin FOREIGN KEY (decided_by_admin_id) REFERENCES admins (id) ON DELETE RESTRICT,
    CONSTRAINT chk_phase_shortlist_decisions_decision CHECK (
        decision IN ('SHORTLISTED', 'REJECTED', 'ELIGIBILITY_GRANTED', 'ELIGIBILITY_REVOKED', 'EVALUATION_UPDATED')
    ),
    CONSTRAINT chk_phase_shortlist_decisions_new_status CHECK (
        new_status IN (
            'NOT_ELIGIBLE',
            'ELIGIBLE',
            'IN_PROGRESS',
            'SUBMITTED',
            'SHORTLISTED',
            'REJECTED',
            'FINALIST',
            'WINNER'
        )
    )
);

CREATE INDEX idx_phase_shortlist_decisions_team_source
    ON phase_shortlist_decisions (team_id, source_phase_id, decided_at);

-- 12. Round 2 & Round 3 team deliverable submission and admin evaluation foundation
CREATE TABLE phase_submissions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    phase_id UUID NOT NULL,
    team_id UUID NOT NULL,
    submitted_by_participant_id UUID,
    title VARCHAR(200) NOT NULL,
    summary TEXT,
    deliverable_url VARCHAR(1000),
    file_storage_key VARCHAR(512),
    file_name VARCHAR(255),
    file_size_bytes BIGINT,
    status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    submitted_at TIMESTAMPTZ,
    evaluation_score NUMERIC(10, 2),
    evaluation_remarks TEXT,
    evaluated_by_admin_id UUID,
    evaluated_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_phase_submissions_phase FOREIGN KEY (phase_id) REFERENCES competition_phases (id) ON DELETE RESTRICT,
    CONSTRAINT fk_phase_submissions_team FOREIGN KEY (team_id) REFERENCES teams (id) ON DELETE RESTRICT,
    CONSTRAINT fk_phase_submissions_participant FOREIGN KEY (submitted_by_participant_id) REFERENCES participants (id) ON DELETE RESTRICT,
    CONSTRAINT fk_phase_submissions_admin FOREIGN KEY (evaluated_by_admin_id) REFERENCES admins (id) ON DELETE RESTRICT,
    CONSTRAINT uk_phase_submissions_phase_team UNIQUE (phase_id, team_id),
    CONSTRAINT chk_phase_submissions_title_not_blank CHECK (char_length(btrim(title)) > 0),
    CONSTRAINT chk_phase_submissions_status CHECK (
        status IN ('DRAFT', 'SUBMITTED', 'UNDER_REVIEW', 'EVALUATED')
    ),
    CONSTRAINT chk_phase_submissions_file_size CHECK (file_size_bytes IS NULL OR file_size_bytes > 0)
);

CREATE INDEX idx_phase_submissions_phase_status
    ON phase_submissions (phase_id, status);
