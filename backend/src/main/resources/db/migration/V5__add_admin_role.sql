-- THIRAN 2027 - SIMULATHON
-- Add explicit role column (SUPER_ADMIN / ADMIN) to admins while promoting the initial bootstrap admin on upgrade.

ALTER TABLE admins
    ADD COLUMN role VARCHAR(32) NOT NULL DEFAULT 'ADMIN';

ALTER TABLE admins
    ADD CONSTRAINT chk_admins_role CHECK (role IN ('SUPER_ADMIN', 'ADMIN'));

UPDATE admins
SET role = 'SUPER_ADMIN'
WHERE id = (
    SELECT id
    FROM admins
    ORDER BY created_at ASC, username ASC
    LIMIT 1
)
  AND NOT EXISTS (
    SELECT 1
    FROM admins
    WHERE role = 'SUPER_ADMIN'
);
