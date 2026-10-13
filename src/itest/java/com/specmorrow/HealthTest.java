package com.specmorrow;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("HealthTest")
class HealthTest extends BaseIntegrationTest {

    @Nested
    @DisplayName("health")
    class Health {

        @Test
        @DisplayName(
                "Should report status UP with liveness and readiness groups when the health"
                        + " endpoint is queried")
        void reportsUp() throws Exception {
            // Act
            final ResultActions response = checkHealth();

            // Assert
            response.andExpect(status().isOk());
            response.andExpect(jsonPath("$.status").value("UP"));
            response.andExpect(jsonPath("$.groups").isArray());
            response.andExpect(jsonPath("$.groups[0]").value("liveness"));
            response.andExpect(jsonPath("$.groups[1]").value("readiness"));
        }
    }

    @Nested
    @DisplayName("actuator")
    class Actuator {

        @Test
        @DisplayName("Should require authentication for routes other than health and info")
        void rejectsAnonymousCallers() throws Exception {
            // Act / Assert
            execute("/env", HttpMethod.GET, null, null).andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Should not expose actuator endpoints other than health and info")
        void closesOtherEndpoints() throws Exception {
            // Act / Assert
            mockMvc.perform(get("/env").with(token(subject(), true))).andExpect(status().isNotFound());
        }
    }

    private ResultActions checkHealth() throws Exception {
        return execute("/health", HttpMethod.GET, null, null);
    }
}
