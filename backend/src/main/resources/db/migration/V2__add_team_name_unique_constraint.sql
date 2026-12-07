-- THIRAN 2027 - SIMULATHON
-- Milestone 3: Enforce case-insensitive uniqueness on team names at the database level.
-- Note: TeamRegistrationService trims and collapses repeated whitespace in team_name before persistence.

CREATE UNIQUE INDEX uk_teams_team_name_lower
    ON teams (LOWER(team_name));
