package com.simulathon.migration;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.flywaydb.core.api.Location;
import org.flywaydb.core.api.configuration.ClassicConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

class FlywayMigrationConfigTest {

    @Test
    void initialMigrationExistsAndDefinesStrictDdlObjects() throws Exception {
        ClassPathResource migration =
            new ClassPathResource("db/migration/V1__init_registration_auth.sql");

        assertThat(migration.exists()).isTrue();

        String sql = new String(migration.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        assertThat(sql)
            .doesNotContain("IF NOT EXISTS")
            .contains("CREATE SEQUENCE team_registration_seq")
            .contains("CREATE TABLE teams")
            .contains("CREATE TABLE participants")
            .contains("CREATE TABLE admins")
            .contains("CREATE UNIQUE INDEX uk_participants_email_lower")
            .contains("CREATE UNIQUE INDEX uk_admins_username_lower")
            .contains("uk_participants_one_leader_per_team")
            .contains("WHERE role = 'LEADER'");
    }

    @Test
    void v2MigrationEnforcesCaseInsensitiveTeamNameUniqueness() throws Exception {
        ClassPathResource migration =
            new ClassPathResource("db/migration/V2__add_team_name_unique_constraint.sql");

        assertThat(migration.exists()).isTrue();

        String sql = new String(migration.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        assertThat(sql)
            .doesNotContain("IF NOT EXISTS")
            .contains("CREATE UNIQUE INDEX uk_teams_team_name_lower")
            .contains("ON teams (LOWER(team_name))");
    }

    @Test
    void v3MigrationAddsAdminActiveStatusColumn() throws Exception {
        ClassPathResource migration =
            new ClassPathResource("db/migration/V3__add_admin_active_status.sql");

        assertThat(migration.exists()).isTrue();

        String sql = new String(migration.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        assertThat(sql)
            .doesNotContain("IF NOT EXISTS")
            .contains("ALTER TABLE admins")
            .contains("ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE");
    }

    @Test
    void v5MigrationAddsAdminRoleColumnAndConstraint() throws Exception {
        ClassPathResource migration =
            new ClassPathResource("db/migration/V5__add_admin_role.sql");

        assertThat(migration.exists()).isTrue();

        String sql = new String(migration.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        assertThat(sql)
            .doesNotContain("IF NOT EXISTS")
            .contains("ALTER TABLE admins")
            .contains("ADD COLUMN role VARCHAR(32) NOT NULL DEFAULT 'ADMIN'")
            .contains("chk_admins_role");
    }

    @Test
    void flywayConfigurationResolvesMigrationLocation() {
        ClassicConfiguration config = new ClassicConfiguration();
        config.setLocations(new Location("classpath:db/migration"));
        config.setBaselineOnMigrate(false);
        config.setValidateOnMigrate(true);

        assertThat(config.getLocations())
            .extracting(Location::getDescriptor)
            .containsExactly("classpath:db/migration");
        assertThat(config.isBaselineOnMigrate()).isFalse();
        assertThat(config.isValidateOnMigrate()).isTrue();
    }

    @Test
    void v4MigrationDefinesCompetitionPhasesQuizEngineAndConstraints() throws Exception {
        ClassPathResource migration =
            new ClassPathResource("db/migration/V4__competition_phases_and_quiz_engine.sql");

        assertThat(migration.exists()).isTrue();

        String sql = new String(migration.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        assertThat(sql)
            .doesNotContain("IF NOT EXISTS")
            .contains("CREATE TABLE competition_phases")
            .contains("CREATE TABLE quizzes")
            .contains("CREATE TABLE quiz_imports")
            .contains("CREATE TABLE quiz_questions")
            .contains("CREATE TABLE quiz_question_options")
            .contains("CREATE TABLE quiz_attempts")
            .contains("CREATE TABLE quiz_attempt_answers")
            .contains("CREATE TABLE quiz_attempt_events")
            .contains("CREATE TABLE team_quiz_results")
            .contains("CREATE TABLE team_phase_statuses")
            .contains("CREATE TABLE phase_shortlist_decisions")
            .contains("CREATE TABLE phase_submissions")
            .contains("CREATE UNIQUE INDEX uk_quiz_question_options_one_correct")
            .contains("CREATE UNIQUE INDEX uk_quiz_attempts_one_active_per_participant")
            .contains("REFERENCES teams (id)")
            .contains("REFERENCES participants (id)")
            .contains("REFERENCES admins (id)");
    }

    @Test
    void v6MigrationAddsSecureExamModePolicyAndAuditColumns() throws Exception {
        ClassPathResource migration =
            new ClassPathResource("db/migration/V6__secure_exam_mode.sql");

        assertThat(migration.exists()).isTrue();

        String sql = new String(migration.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        assertThat(sql)
            .doesNotContain("IF NOT EXISTS")
            .contains("ALTER TABLE quizzes")
            .contains("ADD COLUMN fullscreen_required BOOLEAN NOT NULL DEFAULT TRUE")
            .contains("ADD COLUMN violation_response_policy VARCHAR(32) NOT NULL DEFAULT 'FLAG_FOR_REVIEW'")
            .contains("ALTER TABLE quiz_attempts")
            .contains("ADD COLUMN flagged_for_review BOOLEAN NOT NULL DEFAULT FALSE")
            .contains("chk_quiz_attempt_events_type")
            .contains("TAB_SWITCH")
            .contains("FULLSCREEN_REENTER")
            .contains("CONTEXT_MENU_ATTEMPT");
    }

    @Test
    void v7MigrationDefinesRound2SubmissionsDrivePolicyEvaluationAndPhaseSeed() throws Exception {
        ClassPathResource migration =
            new ClassPathResource("db/migration/V7__round2_submissions_drive_policy_evaluation.sql");

        assertThat(migration.exists()).isTrue();

        String sql = new String(migration.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        assertThat(sql)
            .doesNotContain("IF NOT EXISTS")
            .contains("INSERT INTO competition_phases")
            .contains("ALTER TABLE phase_submissions")
            .contains("CREATE TABLE phase_submission_policies")
            .contains("CREATE TABLE phase_submission_files")
            .contains("CREATE TABLE phase_evaluation_criteria_versions")
            .contains("CREATE TABLE phase_evaluation_criteria_items")
            .contains("CREATE TABLE phase_submission_evaluations");
    }

    @Test
    void allMigrationScriptsResolveInStrictVersionOrderV1ThroughV7() throws Exception {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Resource[] resources = resolver.getResources("classpath:db/migration/V*.sql");

        List<String> filenames = java.util.Arrays.stream(resources)
            .map(Resource::getFilename)
            .sorted()
            .toList();

        assertThat(filenames).containsExactly(
            "V1__init_registration_auth.sql",
            "V2__add_team_name_unique_constraint.sql",
            "V3__add_admin_active_status.sql",
            "V4__competition_phases_and_quiz_engine.sql",
            "V5__add_admin_role.sql",
            "V6__secure_exam_mode.sql",
            "V7__round2_submissions_drive_policy_evaluation.sql"
        );
    }
}
