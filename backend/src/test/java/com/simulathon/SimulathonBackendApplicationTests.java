package com.simulathon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.TimeZone;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "DB_URL=jdbc:postgresql://localhost:5432/simulathon",
    "DB_USERNAME=",
    "DB_PASSWORD=",
    "spring.flyway.enabled=false"
})
class SimulathonBackendApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void contextLoadsWithUtcTimezone() {
        assertThat(TimeZone.getDefault().getID()).isEqualTo("UTC");
    }

    @Test
    void publicHealthEndpointIsAccessibleAndReturnsUtcMetadata() throws Exception {
        mockMvc.perform(get("/api/v1/public/health"))
            .andExpect(status().is(anyOf(is(200), is(503))))
            .andExpect(jsonPath("$.service").value("simulathon-backend"))
            .andExpect(jsonPath("$.profile").value("dev"))
            .andExpect(jsonPath("$.timezone").value("UTC"))
            .andExpect(jsonPath("$.timestamp").value(endsWith("Z")))
            .andExpect(jsonPath("$.database.database").value("PostgreSQL"))
            .andExpect(jsonPath("$.database.status").value(anyOf(is("UP"), is("DOWN"))));
    }

    @Test
    void corsAllowsReactDevOrigin() throws Exception {
        mockMvc.perform(
                options("/api/v1/public/health")
                    .header("Origin", "http://localhost:5173")
                    .header("Access-Control-Request-Method", "GET")
            )
            .andExpect(status().isOk())
            .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }

    @Test
    void protectedEndpointReturnsJson401WhenUnauthenticated() throws Exception {
        mockMvc.perform(get("/api/v1/protected/check"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(jsonPath("$.error").value("Unauthorized"))
            .andExpect(jsonPath("$.message").value("Authentication required"))
            .andExpect(jsonPath("$.path").value("/api/v1/protected/check"))
            .andExpect(jsonPath("$.timestamp").value(endsWith("Z")));
    }
}
