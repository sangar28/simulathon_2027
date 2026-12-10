-- THIRAN 2027 - SIMULATHON
-- Round 2: Engineering Ideation & Design
-- Idempotent competition phase seeding (ROUND_1, ROUND_2, ROUND_3),
-- multi-file Google Drive submission metadata, admin-configurable upload policy,
-- versioned evaluation criteria, and auditable team evaluations.

-- 1. Idempotently initialize missing competition phases as DRAFT & disabled
--    without modifying or overwriting any existing phase configurations.
INSERT INTO competition_phases (
    phase_code,
    display_order,
    title,
    description,
    timezone,
    status,
    enabled
)
SELECT
    'ROUND_1',
    1,
    'Round 1 — Engineering Olympiad',
    'Online individual MCQ assessment covering engineering fundamentals and analytical reasoning.',
    'Asia/Kolkata',
    'DRAFT',
    FALSE
WHERE NOT EXISTS (SELECT 1 FROM competition_phases WHERE phase_code = 'ROUND_1')
  AND NOT EXISTS (SELECT 1 FROM competition_phases WHERE display_order = 1);

INSERT INTO competition_phases (
    phase_code,
    display_order,
    title,
    description,
    timezone,
    status,
    enabled
)
SELECT
    'ROUND_2',
    2,
    'Round 2 — Engineering Ideation & Design',
    'Shortlisted teams submit their engineering idea, problem analysis, sketches, drawings, CAD representations, working principle, materials, feasibility, and expected performance.',
    'Asia/Kolkata',
    'DRAFT',
    FALSE
WHERE NOT EXISTS (SELECT 1 FROM competition_phases WHERE phase_code = 'ROUND_2')
  AND NOT EXISTS (SELECT 1 FROM competition_phases WHERE display_order = 2);

INSERT INTO competition_phases (
    phase_code,
    display_order,
    title,
    description,
    timezone,
    status,
    enabled
)
SELECT
    'ROUND_3',
    3,
    'Round 3 — Simulation & Hardware Challenge',
    'Final offline on-campus simulation and hardware challenge at Sri Eshwar College of Engineering, Coimbatore.',
    'Asia/Kolkata',
    'DRAFT',
    FALSE
WHERE NOT EXISTS (SELECT 1 FROM competition_phases WHERE phase_code = 'ROUND_3')
  AND NOT EXISTS (SELECT 1 FROM competition_phases WHERE display_order = 3);

-- 2. Extend existing phase_submissions for Round 2 multi-file Drive storage & evaluation tracking
ALTER TABLE phase_submissions
    ADD COLUMN notes TEXT,
    ADD COLUMN drive_folder_id VARCHAR(128),
    ADD COLUMN last_modified_by_participant_id UUID,
    ADD COLUMN evaluation_criteria_version INT,
    ADD COLUMN evaluation_finalized BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE phase_submissions
    ADD CONSTRAINT fk_phase_submissions_last_modified_by
        FOREIGN KEY (last_modified_by_participant_id) REFERENCES participants (id) ON DELETE RESTRICT;

-- 3. Admin-configurable submission upload policy per competition phase
CREATE TABLE phase_submission_policies (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    phase_id UUID NOT NULL,
    max_file_size_bytes BIGINT NOT NULL DEFAULT 52428800,
    max_files_per_team INT NOT NULL DEFAULT 10,
    allowed_extensions_json TEXT NOT NULL,
    allowed_mime_types_json TEXT NOT NULL,
    uploads_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    allow_file_removal BOOLEAN NOT NULL DEFAULT TRUE,
    allow_file_replacement BOOLEAN NOT NULL DEFAULT TRUE,
    prescribed_template_name VARCHAR(255),
    prescribed_template_url VARCHAR(1000),
    updated_by_admin_id UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_phase_submission_policies_phase UNIQUE (phase_id),
    CONSTRAINT fk_phase_submission_policies_phase FOREIGN KEY (phase_id) REFERENCES competition_phases (id) ON DELETE RESTRICT,
    CONSTRAINT fk_phase_submission_policies_admin FOREIGN KEY (updated_by_admin_id) REFERENCES admins (id) ON DELETE RESTRICT,
    CONSTRAINT chk_phase_submission_policies_max_size CHECK (max_file_size_bytes > 0),
    CONSTRAINT chk_phase_submission_policies_max_files CHECK (max_files_per_team > 0)
);

-- Seed default Round 2 upload policy (50 MB max individual file, 10 files default, admin configurable)
INSERT INTO phase_submission_policies (
    phase_id,
    max_file_size_bytes,
    max_files_per_team,
    allowed_extensions_json,
    allowed_mime_types_json,
    uploads_enabled,
    allow_file_removal,
    allow_file_replacement
)
SELECT
    cp.id,
    52428800,
    10,
    '["pdf","png","jpg","jpeg","docx","pptx","zip","step","stp","stl"]',
    '["application/pdf","image/png","image/jpeg","application/vnd.openxmlformats-officedocument.wordprocessingml.document","application/vnd.openxmlformats-officedocument.presentationml.presentation","application/zip","application/x-zip-compressed","application/step","model/step","application/sla","model/stl","application/octet-stream"]',
    TRUE,
    TRUE,
    TRUE
FROM competition_phases cp
WHERE cp.phase_code = 'ROUND_2'
  AND NOT EXISTS (
      SELECT 1 FROM phase_submission_policies p WHERE p.phase_id = cp.id
  );

-- 4. Multi-file submission & Google Drive resumable upload tracking
CREATE TABLE phase_submission_files (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    submission_id UUID NOT NULL,
    uploaded_by_participant_id UUID NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    sanitized_filename VARCHAR(255) NOT NULL,
    file_extension VARCHAR(32) NOT NULL,
    declared_mime_type VARCHAR(150),
    detected_mime_type VARCHAR(150),
    expected_size_bytes BIGINT NOT NULL,
    uploaded_size_bytes BIGINT,
    sha256_checksum VARCHAR(64),
    upload_status VARCHAR(32) NOT NULL DEFAULT 'PENDING_UPLOAD',
    drive_file_id VARCHAR(128),
    drive_parent_folder_id VARCHAR(128),
    drive_resumable_session_uri TEXT,
    drive_owner_email VARCHAR(255),
    drive_md5_checksum VARCHAR(64),
    replaces_file_id UUID,
    replaced_by_file_id UUID,
    idempotency_key VARCHAR(128),
    failure_reason VARCHAR(500),
    upload_initialized_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    uploaded_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    deleted_by_participant_id UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_phase_submission_files_submission FOREIGN KEY (submission_id) REFERENCES phase_submissions (id) ON DELETE RESTRICT,
    CONSTRAINT fk_phase_submission_files_uploader FOREIGN KEY (uploaded_by_participant_id) REFERENCES participants (id) ON DELETE RESTRICT,
    CONSTRAINT fk_phase_submission_files_replaces FOREIGN KEY (replaces_file_id) REFERENCES phase_submission_files (id) ON DELETE SET NULL,
    CONSTRAINT fk_phase_submission_files_replaced_by FOREIGN KEY (replaced_by_file_id) REFERENCES phase_submission_files (id) ON DELETE SET NULL,
    CONSTRAINT fk_phase_submission_files_deleted_by FOREIGN KEY (deleted_by_participant_id) REFERENCES participants (id) ON DELETE RESTRICT,
    CONSTRAINT chk_phase_submission_files_status CHECK (
        upload_status IN ('PENDING_UPLOAD', 'UPLOADING', 'UPLOADED', 'FAILED', 'CANCELLED', 'DELETED', 'REPLACED')
    ),
    CONSTRAINT chk_phase_submission_files_expected_size CHECK (expected_size_bytes > 0),
    CONSTRAINT chk_phase_submission_files_uploaded_size CHECK (uploaded_size_bytes IS NULL OR uploaded_size_bytes >= 0)
);

CREATE INDEX idx_phase_submission_files_submission_status
    ON phase_submission_files (submission_id, upload_status);

CREATE UNIQUE INDEX uk_phase_submission_files_idempotency
    ON phase_submission_files (submission_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

-- 5. Versioned evaluation criteria & items (supports dynamic admin updates while preserving past scores)
CREATE TABLE phase_evaluation_criteria_versions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    phase_id UUID NOT NULL,
    version_number INT NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    is_proposed_default BOOLEAN NOT NULL DEFAULT FALSE,
    total_weight NUMERIC(5, 2) NOT NULL DEFAULT 100.00,
    notes VARCHAR(500),
    created_by_admin_id UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_phase_eval_criteria_version UNIQUE (phase_id, version_number),
    CONSTRAINT fk_phase_eval_criteria_phase FOREIGN KEY (phase_id) REFERENCES competition_phases (id) ON DELETE RESTRICT,
    CONSTRAINT fk_phase_eval_criteria_admin FOREIGN KEY (created_by_admin_id) REFERENCES admins (id) ON DELETE RESTRICT,
    CONSTRAINT chk_phase_eval_criteria_version_positive CHECK (version_number > 0),
    CONSTRAINT chk_phase_eval_criteria_total_weight CHECK (total_weight = 100.00)
);

CREATE TABLE phase_evaluation_criteria_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    criteria_version_id UUID NOT NULL,
    display_order INT NOT NULL,
    name VARCHAR(150) NOT NULL,
    description VARCHAR(500),
    weight_percent NUMERIC(5, 2) NOT NULL,
    max_score NUMERIC(8, 2) NOT NULL,
    CONSTRAINT uk_phase_eval_criteria_item_order UNIQUE (criteria_version_id, display_order),
    CONSTRAINT fk_phase_eval_criteria_items_version FOREIGN KEY (criteria_version_id) REFERENCES phase_evaluation_criteria_versions (id) ON DELETE CASCADE,
    CONSTRAINT chk_phase_eval_criteria_item_name CHECK (char_length(btrim(name)) > 0),
    CONSTRAINT chk_phase_eval_criteria_item_weight CHECK (weight_percent > 0 AND weight_percent <= 100),
    CONSTRAINT chk_phase_eval_criteria_item_max_score CHECK (max_score > 0)
);

-- Seed proposed Round 2 evaluation rubric v1 (total weight = 100%)
INSERT INTO phase_evaluation_criteria_versions (
    phase_id,
    version_number,
    is_active,
    is_proposed_default,
    total_weight,
    notes
)
SELECT
    cp.id,
    1,
    TRUE,
    TRUE,
    100.00,
    'Proposed default evaluation criteria subject to organizing committee approval.'
FROM competition_phases cp
WHERE cp.phase_code = 'ROUND_2'
  AND NOT EXISTS (
      SELECT 1 FROM phase_evaluation_criteria_versions v WHERE v.phase_id = cp.id
  );

INSERT INTO phase_evaluation_criteria_items (criteria_version_id, display_order, name, description, weight_percent, max_score)
SELECT v.id, 1, 'Problem Understanding', 'Clarity of problem identification, engineering context, and constraints analysis.', 15.00, 15.00
FROM phase_evaluation_criteria_versions v
JOIN competition_phases cp ON cp.id = v.phase_id
WHERE cp.phase_code = 'ROUND_2' AND v.version_number = 1
  AND NOT EXISTS (SELECT 1 FROM phase_evaluation_criteria_items i WHERE i.criteria_version_id = v.id AND i.display_order = 1);

INSERT INTO phase_evaluation_criteria_items (criteria_version_id, display_order, name, description, weight_percent, max_score)
SELECT v.id, 2, 'Innovation & Originality', 'Novelty of the engineering concept and creative problem-solving approach.', 20.00, 20.00
FROM phase_evaluation_criteria_versions v
JOIN competition_phases cp ON cp.id = v.phase_id
WHERE cp.phase_code = 'ROUND_2' AND v.version_number = 1
  AND NOT EXISTS (SELECT 1 FROM phase_evaluation_criteria_items i WHERE i.criteria_version_id = v.id AND i.display_order = 2);

INSERT INTO phase_evaluation_criteria_items (criteria_version_id, display_order, name, description, weight_percent, max_score)
SELECT v.id, 3, 'Engineering Design', 'Quality of conceptual sketches, engineering drawings, CAD models, and working principle.', 20.00, 20.00
FROM phase_evaluation_criteria_versions v
JOIN competition_phases cp ON cp.id = v.phase_id
WHERE cp.phase_code = 'ROUND_2' AND v.version_number = 1
  AND NOT EXISTS (SELECT 1 FROM phase_evaluation_criteria_items i WHERE i.criteria_version_id = v.id AND i.display_order = 3);

INSERT INTO phase_evaluation_criteria_items (criteria_version_id, display_order, name, description, weight_percent, max_score)
SELECT v.id, 4, 'Technical Feasibility', 'Practical applicability, material/component selection, and manufacturability.', 15.00, 15.00
FROM phase_evaluation_criteria_versions v
JOIN competition_phases cp ON cp.id = v.phase_id
WHERE cp.phase_code = 'ROUND_2' AND v.version_number = 1
  AND NOT EXISTS (SELECT 1 FROM phase_evaluation_criteria_items i WHERE i.criteria_version_id = v.id AND i.display_order = 4);

INSERT INTO phase_evaluation_criteria_items (criteria_version_id, display_order, name, description, weight_percent, max_score)
SELECT v.id, 5, 'Simulation & Analysis', 'Analytical justification, expected performance metrics, and engineering calculations.', 20.00, 20.00
FROM phase_evaluation_criteria_versions v
JOIN competition_phases cp ON cp.id = v.phase_id
WHERE cp.phase_code = 'ROUND_2' AND v.version_number = 1
  AND NOT EXISTS (SELECT 1 FROM phase_evaluation_criteria_items i WHERE i.criteria_version_id = v.id AND i.display_order = 5);

INSERT INTO phase_evaluation_criteria_items (criteria_version_id, display_order, name, description, weight_percent, max_score)
SELECT v.id, 6, 'Presentation & Demonstration', 'Clarity, structure, and completeness of technical documentation and visual artifacts.', 10.00, 10.00
FROM phase_evaluation_criteria_versions v
JOIN competition_phases cp ON cp.id = v.phase_id
WHERE cp.phase_code = 'ROUND_2' AND v.version_number = 1
  AND NOT EXISTS (SELECT 1 FROM phase_evaluation_criteria_items i WHERE i.criteria_version_id = v.id AND i.display_order = 6);

-- 6. Auditable team submission evaluation history (draft & finalized records)
CREATE TABLE phase_submission_evaluations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    submission_id UUID NOT NULL,
    criteria_version_id UUID NOT NULL,
    evaluation_status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    total_weighted_score NUMERIC(10, 2) NOT NULL,
    remarks TEXT,
    criterion_scores_json TEXT NOT NULL,
    evaluated_by_admin_id UUID NOT NULL,
    finalized_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_phase_submission_evaluations_submission FOREIGN KEY (submission_id) REFERENCES phase_submissions (id) ON DELETE RESTRICT,
    CONSTRAINT fk_phase_submission_evaluations_criteria FOREIGN KEY (criteria_version_id) REFERENCES phase_evaluation_criteria_versions (id) ON DELETE RESTRICT,
    CONSTRAINT fk_phase_submission_evaluations_admin FOREIGN KEY (evaluated_by_admin_id) REFERENCES admins (id) ON DELETE RESTRICT,
    CONSTRAINT chk_phase_submission_evaluations_status CHECK (evaluation_status IN ('DRAFT', 'FINALIZED')),
    CONSTRAINT chk_phase_submission_evaluations_score CHECK (total_weighted_score >= 0)
);

CREATE INDEX idx_phase_submission_evaluations_submission
    ON phase_submission_evaluations (submission_id, created_at DESC);
