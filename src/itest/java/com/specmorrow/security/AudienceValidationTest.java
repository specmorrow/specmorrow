package com.specmorrow.security;

import com.specmorrow.BaseIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Real JWT decoder: signed tokens are verified against a local JWK set, no MockMvc jwt() shortcut. */
@DisplayName("AudienceValidationTest")
class AudienceValidationTest extends BaseIntegrationTest {

    private static final String INITIALIZE =
            "{\"jsonrpc\":\"2.0\",\"id\":\"1\",\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-06-18\","
                    + "\"capabilities\":{},\"clientInfo\":{\"name\":\"itest\",\"version\":\"1\"}}}";

    @DynamicPropertySource
    static void decoder(final DynamicPropertyRegistry registry) {
        TestJwks.register(registry);
    }

    @Nested
    @DisplayName("api")
    class Api {

        @Test
        @DisplayName("Should reject a signed token issued for another audience on /api")
        void rejectsOtherAudience() throws Exception {
            // Act / Assert
            mockMvc.perform(get("/api/projects").header("Authorization", "Bearer " + TestJwks.token("other-api")))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Should authenticate a signed token carrying the Specmorrow audience on /api")
        void acceptsSpecmorrowAudience() throws Exception {
            // Act / Assert
            mockMvc.perform(get("/api/projects").header("Authorization", "Bearer " + TestJwks.token("specmorrow-api")))
                    .andExpect(status().is2xxSuccessful());
        }
    }

    @Nested
    @DisplayName("mcp")
    class Mcp {

        @Test
        @DisplayName("Should reject a signed token issued for another audience on /mcp")
        void rejectsOtherAudience() throws Exception {
            // Act / Assert
            mockMvc.perform(initialize(TestJwks.token("other-api"))).andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Should accept a signed token carrying the Specmorrow audience on /mcp")
        void acceptsSpecmorrowAudience() throws Exception {
            // Act / Assert
            mockMvc.perform(initialize(TestJwks.token("specmorrow-api"))).andExpect(status().isOk());
        }
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder initialize(
            final String token) {
        return post("/mcp")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                .content(INITIALIZE);
    }
}
