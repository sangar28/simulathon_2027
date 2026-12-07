-- THIRAN 2027 - SIMULATHON
-- Milestone 1: Initial schema for team registration, participant accounts, and admin accounts.

-- Sequential generator for Team Registration IDs (formatted in service as TH27-SIM-0001, TH27-SIM-0002, ...)
CREATE SEQUENCE team_registration_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

-- Teams table
CREATE TABLE teams (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_registration_id VARCHAR(32) NOT NULL,
    team_name VARCHAR(150) NOT NULL,
    college_name VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_teams_team_registration_id UNIQUE (team_registration_id),
    CONSTRAINT chk_teams_registration_id_not_blank CHECK (char_length(btrim(team_registration_id)) > 0),
    CONSTRAINT chk_teams_team_name_not_blank CHECK (char_length(btrim(team_name)) > 0),
    CONSTRAINT chk_teams_college_name_not_blank CHECK (char_length(btrim(college_name)) > 0)
);

-- Individual participant accounts (3 to 4 participants per team enforced transactionally in service layer)
-- Note: Registration and authentication services must trim and lowercase email identifiers before persistence and lookup.
CREATE TABLE participants (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    email VARCHAR(255) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    department VARCHAR(120) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_participants_team FOREIGN KEY (team_id) REFERENCES teams (id) ON DELETE RESTRICT,
    CONSTRAINT uk_participants_email UNIQUE (email),
    CONSTRAINT chk_participants_role CHECK (role IN ('LEADER', 'MEMBER')),
    CONSTRAINT chk_participants_full_name_not_blank CHECK (char_length(btrim(full_name)) > 0),
    CONSTRAINT chk_participants_email_not_blank CHECK (char_length(btrim(email)) > 0),
    CONSTRAINT chk_participants_phone_not_blank CHECK (char_length(btrim(phone)) > 0),
    CONSTRAINT chk_participants_department_not_blank CHECK (char_length(btrim(department)) > 0),
    CONSTRAINT chk_participants_password_hash_not_blank CHECK (char_length(btrim(password_hash)) > 0)
);

CREATE INDEX idx_participants_team_id
    ON participants (team_id);

-- Enforce case-insensitive email uniqueness across all participants
-- Registration service must trim and lowercase emails before persistence so trimmed variants cannot collide.
CREATE UNIQUE INDEX uk_participants_email_lower
    ON participants (LOWER(email));

-- Enforce at most one LEADER per team at the database level
CREATE UNIQUE INDEX uk_participants_one_leader_per_team
    ON participants (team_id)
    WHERE role = 'LEADER';

-- Separate admin accounts table (no default admin seeded)
-- Note: Admin service must trim and lowercase usernames before persistence and lookup.
CREATE TABLE admins (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    username VARCHAR(100) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_admins_username UNIQUE (username),
    CONSTRAINT chk_admins_username_not_blank CHECK (char_length(btrim(username)) > 0),
    CONSTRAINT chk_admins_password_hash_not_blank CHECK (char_length(btrim(password_hash)) > 0)
);

-- Enforce case-insensitive username uniqueness across all admins
-- Admin service must trim and lowercase usernames before persistence.
CREATE UNIQUE INDEX uk_admins_username_lower
    ON admins (LOWER(username));
