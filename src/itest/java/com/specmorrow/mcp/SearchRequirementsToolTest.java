package com.specmorrow.mcp;

import java.util.Map;

import io.modelcontextprotocol.client.McpSyncClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SearchRequirementsToolTest")
class SearchRequirementsToolTest extends McpIntegrationTest {
    @Nested
    @DisplayName("search_requirements")
    class Search {
        @Test
        @DisplayName("Should find a requirement by words and put an exact ID first, without scenarios")
        void searches() throws Exception {
            // Arrange
            connect();
            final McpSyncClient client = client(owner);

            // Act
            final ToolResult words = call(client, "search_requirements", Map.of("project", ref, "query", "benefit accumulation"));
            final ToolResult exact = call(client, "search_requirements", Map.of("project", ref, "query", "RI-EX-0002"));

            // Assert
            assertThat(words.json().path("results").get(0).path("id").asText()).isEqualTo("MEM-PO-0001");
            assertThat(words.text()).doesNotContain("Tracked");
            assertThat(exact.json().path("results").get(0).path("id").asText()).isEqualTo("RI-EX-0002");
        }

        @Test
        @DisplayName("Should return at most 10 results by default and cap an explicit limit at 25")
        void limits() throws Exception {
            // Arrange
            connect();
            final McpSyncClient client = client(owner);

            // Act
            final ToolResult byDefault = call(client, "search_requirements", Map.of("project", ref, "query", "sprawling"));
            final ToolResult capped = call(client, "search_requirements", Map.of("project", ref, "query", "sprawling", "limit", 100));

            // Assert
            assertThat(byDefault.json().path("results")).hasSize(10);
            assertThat(capped.json().path("results")).hasSize(25);
        }

        @Test
        @DisplayName("Should refuse an argument the tool does not define")
        void rejectsUnknownArgument() throws Exception {
            // Arrange
            connect();

            // Act
            final ToolResult result = call(client(owner), "search_requirements",
                    Map.of("project", ref, "query", "x", "surprise", "yes"));

            // Assert
            assertThat(result.error()).isTrue();
        }

        @Test
        @DisplayName("Should answer a non-member exactly as for a project that does not exist")
        void nonDisclosing() throws Exception {
            // Arrange
            connect();
            final McpSyncClient stranger = client(subject());

            // Act / Assert
            assertThat(call(stranger, "search_requirements", Map.of("project", ref, "query", "x")).text())
                    .isEqualTo(call(stranger, "search_requirements", Map.of("project", "no-such-project", "query", "x")).text());
        }
    }
}
