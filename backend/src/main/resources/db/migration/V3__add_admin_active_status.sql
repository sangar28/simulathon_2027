-- THIRAN 2027 - SIMULATHON
-- Add active status flag to admins for safe account activation/deactivation while keeping a single ADMIN role.

ALTER TABLE admins
    ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;
