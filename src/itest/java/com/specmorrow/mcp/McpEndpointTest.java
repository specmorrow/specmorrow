package com.specmorrow.mcp;

import com.specmorrow.BaseIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("McpEndpointTest")
class McpEndpointTest extends BaseIntegrationTest {

    private static final String INITIALIZE =
            "{\"jsonrpc\":\"2.0\",\"id\":\"1\",\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-06-18\","
                    + "\"capabilities\":{},\"clientInfo\":{\"name\":\"itest\",\"version\":\"1\"}}}";

    @Nested
    @DisplayName("initialize")
    class Initialize {

        @Test
        @DisplayName("Should answer an authenticated MCP initialize request on /mcp")
        void answers() throws Exception {
            // Act / Assert
            mockMvc.perform(post("/mcp")
                            .with(token(subject(), false))
                            .contentType(MediaType.APPLICATION_JSON)
                            .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                            .content(INITIALIZE))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Should reject an unauthenticated request to /mcp")
        void rejects() throws Exception {
            // Act / Assert
            mockMvc.perform(post("/mcp")
                            .contentType(MediaType.APPLICATION_JSON)
                            .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                            .content(INITIALIZE))
                    .andExpect(status().isUnauthorized());
        }
    }
}
