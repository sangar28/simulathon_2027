package com.simulathon.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTest {

    private static final Clock FIXED_UTC_CLOCK =
        Clock.fixed(Instant.parse("2027-01-28T04:00:00Z"), ZoneOffset.UTC);

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
            .standaloneSetup(new TestValidationController())
            .setControllerAdvice(new GlobalExceptionHandler(FIXED_UTC_CLOCK))
            .build();
    }

    @Test
    void returns400WithFieldErrorsOnJakartaValidationFailure() throws Exception {
        mockMvc.perform(
                post("/test/validate")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"\"}")
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.error").value("Bad Request"))
            .andExpect(jsonPath("$.message").value("Request validation failed"))
            .andExpect(jsonPath("$.validationErrors.name").value("must not be blank"))
            .andExpect(jsonPath("$.path").value("/test/validate"));
    }

    @Test
    void returns400OnMalformedJson() throws Exception {
        mockMvc.perform(
                post("/test/validate")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{invalid-json")
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.message").value("Malformed JSON request body"));
    }

    @Test
    void returns500WithSafeMessageOnUnexpectedException() throws Exception {
        mockMvc.perform(get("/test/boom"))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.status").value(500))
            .andExpect(jsonPath("$.message").value("An unexpected error occurred"))
            .andExpect(jsonPath("$.path").value("/test/boom"));
    }

    record SamplePayload(@NotBlank(message = "must not be blank") String name) {}

    @RestController
    @RequestMapping("/test")
    static class TestValidationController {

        @PostMapping("/validate")
        String validate(@Valid @RequestBody SamplePayload payload) {
            return payload.name();
        }

        @GetMapping("/boom")
        String boom() {
            throw new IllegalStateException("internal sensitive trace");
        }
    }
}
