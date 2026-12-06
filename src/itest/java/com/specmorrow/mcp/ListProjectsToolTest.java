package com.specmorrow.mcp;

import java.util.Map;

import io.modelcontextprotocol.client.McpSyncClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ListProjectsToolTest")
class ListProjectsToolTest extends McpIntegrationTest {
    @Nested
    @DisplayName("list_projects")
    class ListProjects {
        @Test
        @DisplayName("Should list a member's project with its baseline commit")
        void listsMemberProject() throws Exception {
            // Arrange
            connect();
            final McpSyncClient client = client(owner);

            // Act
            final ToolResult result = call(client, "list_projects", Map.of());

            // Assert
            assertThat(result.error()).isFalse();
            final tools.jackson.databind.JsonNode entries = result.json().isArray() ? result.json() : result.json().path("projects");
            assertThat(texts(entries, "ref")).contains(ref);
            entries.forEach(entry -> {
                if (entry.path("ref").asText().equals(ref)) {
                    assertThat(entry.path("baselineCommit").asText()).isEqualTo(commit);
                    assertThat(entry.path("member").asBoolean()).isTrue();
                }
            });
        }

        @Test
        @DisplayName("Should not reveal a project to a caller who cannot access it")
        void hidesOtherProjects() throws Exception {
            // Arrange
            connect();
            final McpSyncClient stranger = client(subject());

            // Act
            final ToolResult result = call(stranger, "list_projects", Map.of());

            // Assert
            assertThat(result.text()).doesNotContain(ref);
        }
    }
}
