package com.specmorrow.mcp;

import java.util.Map;

import io.modelcontextprotocol.client.McpSyncClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("CatalogueToolTest")
class CatalogueToolTest extends McpIntegrationTest {
    @Nested
    @DisplayName("catalogue")
    class Catalogue {
        @Test
        @DisplayName("Should list every capability in path order with the baseline commit")
        void listsCapabilities() throws Exception {
            // Arrange
            connect();

            // Act
            final ToolResult result = call(client(owner), "catalogue", Map.of("project", ref));

            // Assert
            assertThat(result.error()).isFalse();
            assertThat(result.json().path("baselineCommit").asText()).isEqualTo(commit);
            assertThat(texts(result.json().path("capabilities"), "path"))
                    .containsExactly("big/cap", "mem/policy", "ri/exposure", "se/access");
        }

        @Test
        @DisplayName("Should answer a non-member exactly as for a project that does not exist")
        void nonDisclosing() throws Exception {
            // Arrange
            connect();
            final McpSyncClient stranger = client(subject());

            // Act
            final ToolResult existing = call(stranger, "catalogue", Map.of("project", ref));
            final ToolResult missing = call(stranger, "catalogue", Map.of("project", "no-such-project"));

            // Assert
            assertThat(existing.error()).isTrue();
            assertThat(existing.text()).isEqualTo(missing.text());
        }

        @Test
        @DisplayName("Should say that no baseline is available for a project without one")
        void noBaseline() throws Exception {
            // Arrange
            final String lonely = subject();
            final String lonelyRef = projects().createOwnedProject(lonely);

            // Act
            final ToolResult result = call(client(lonely), "catalogue", Map.of("project", lonelyRef));

            // Assert
            assertThat(result.error()).isTrue();
            assertThat(result.text()).contains("No baseline");
        }
    }
}
