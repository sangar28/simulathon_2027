package com.simulathon.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.simulathon.service.HealthService;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class PublicHealthControllerTest {

    private static final Clock FIXED_UTC_CLOCK =
        Clock.fixed(Instant.parse("2027-01-28T04:00:00Z"), ZoneOffset.UTC);

    private MockMvc buildMockMvc(HealthService service) {
        ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        return MockMvcBuilders
            .standaloneSetup(new PublicHealthController(service))
            .setMessageConverters(new MappingJackson2HttpMessageConverter(objectMapper))
            .build();
    }

    @Test
    void returnsHttp200WhenDatabaseConnectivitySucceeds() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);
        ResultSet resultSet = mock(ResultSet.class);
        DatabaseMetaData metaData = mock(DatabaseMetaData.class);

        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.prepareStatement("SELECT 1")).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(resultSet);
        when(resultSet.next()).thenReturn(true);
        when(resultSet.getInt(1)).thenReturn(1);
        when(connection.getMetaData()).thenReturn(metaData);
        when(metaData.getDatabaseProductName()).thenReturn("PostgreSQL");

        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("dev");

        HealthService service = new HealthService(env, dataSource, FIXED_UTC_CLOCK);
        MockMvc mockMvc = buildMockMvc(service);

        mockMvc.perform(get("/api/v1/public/health"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"))
            .andExpect(jsonPath("$.service").value("simulathon-backend"))
            .andExpect(jsonPath("$.profile").value("dev"))
            .andExpect(jsonPath("$.timestamp").value("2027-01-28T04:00:00Z"))
            .andExpect(jsonPath("$.timezone").value("UTC"))
            .andExpect(jsonPath("$.database.status").value("UP"))
            .andExpect(jsonPath("$.database.database").value("PostgreSQL"))
            .andExpect(jsonPath("$.database.message").value("Database connectivity verified"));
    }

    @Test
    void returnsHttp503AndSanitizedFailureWhenDatabaseUnavailable() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        when(dataSource.getConnection())
            .thenThrow(new SQLException("Connection to jdbc:postgresql://secret-host refused"));

        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");

        HealthService service = new HealthService(env, dataSource, FIXED_UTC_CLOCK);
        MockMvc mockMvc = buildMockMvc(service);

        mockMvc.perform(get("/api/v1/public/health"))
            .andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.status").value("DEGRADED"))
            .andExpect(jsonPath("$.profile").value("prod"))
            .andExpect(jsonPath("$.timezone").value("UTC"))
            .andExpect(jsonPath("$.database.status").value("DOWN"))
            .andExpect(jsonPath("$.database.database").value("PostgreSQL"))
            .andExpect(jsonPath("$.database.message").value("Database connectivity check failed"));
    }
}
