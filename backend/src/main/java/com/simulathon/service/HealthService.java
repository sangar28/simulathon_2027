package com.simulathon.service;

import com.simulathon.dto.DatabaseHealthDto;
import com.simulathon.dto.HealthResponse;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

@Service
public class HealthService {

    private static final Logger log = LoggerFactory.getLogger(HealthService.class);
    private static final String HEALTH_CHECK_SQL = "SELECT 1";
    private static final int QUERY_TIMEOUT_SECONDS = 2;

    private final Environment environment;
    private final DataSource dataSource;
    private final Clock utcClock;

    public HealthService(
        Environment environment,
        DataSource dataSource,
        Clock utcClock
    ) {
        this.environment = environment;
        this.dataSource = dataSource;
        this.utcClock = utcClock;
    }

    public HealthResponse getHealth() {
        String[] activeProfiles = environment.getActiveProfiles();
        String profile = activeProfiles.length > 0
            ? String.join(",", activeProfiles)
            : "default";

        DatabaseHealthDto databaseHealth = checkDatabaseConnectivity();
        String applicationStatus = "UP".equals(databaseHealth.status()) ? "UP" : "DEGRADED";

        return new HealthResponse(
            applicationStatus,
            "simulathon-backend",
            profile,
            Instant.now(utcClock),
            "UTC",
            databaseHealth
        );
    }

    private DatabaseHealthDto checkDatabaseConnectivity() {
        try (
            Connection connection = dataSource.getConnection();
            PreparedStatement statement = connection.prepareStatement(HEALTH_CHECK_SQL)
        ) {
            statement.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next() && resultSet.getInt(1) == 1) {
                    String productName = resolveDatabaseProduct(connection);
                    return new DatabaseHealthDto(
                        "UP",
                        productName,
                        "Database connectivity verified"
                    );
                }
            }
            return new DatabaseHealthDto(
                "DOWN",
                "PostgreSQL",
                "Database health query returned an unexpected result"
            );
        } catch (SQLException | RuntimeException ex) {
            log.warn("Database connectivity check failed: {}", ex.getMessage());
            return new DatabaseHealthDto(
                "DOWN",
                "PostgreSQL",
                "Database connectivity check failed"
            );
        }
    }

    private String resolveDatabaseProduct(Connection connection) {
        try {
            String product = connection.getMetaData().getDatabaseProductName();
            return (product != null && !product.isBlank()) ? product : "PostgreSQL";
        } catch (SQLException ex) {
            return "PostgreSQL";
        }
    }
}
