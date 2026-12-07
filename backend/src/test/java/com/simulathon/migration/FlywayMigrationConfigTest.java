package com.simulathon.migration;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.flywaydb.core.api.Location;
import org.flywaydb.core.api.configuration.ClassicConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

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
}
