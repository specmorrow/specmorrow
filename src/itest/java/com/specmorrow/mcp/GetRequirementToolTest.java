package com.specmorrow.mcp;

import java.util.List;
import java.util.Map;

import io.modelcontextprotocol.client.McpSyncClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("GetRequirementToolTest")
class GetRequirementToolTest extends McpIntegrationTest {
    private static final List<Map<String, Object>> WANTED = List.of(Map.of("id", "MEM-PO-0001"), Map.of("id", "NO-SUCH-0001"));

    @Nested
    @DisplayName("get_requirement")
    class Get {
        @Test
        @DisplayName("Should return a known requirement in full and report an unknown one individually")
        void readsAndReportsMissing() throws Exception {
            // Arrange
            connect();

            // Act
            final ToolResult result = call(client(owner), "get_requirement", Map.of("project", ref, "requirements", WANTED));

            // Assert
            assertThat(result.error()).as(result.text()).isFalse();
            assertThat(result.json().path("found")).hasSize(1);
            assertThat(result.json().path("found").get(0).path("scenarios").get(0).path("name").asText()).isEqualTo("Tracked");
            assertThat(texts(result.json().path("notFound").isArray() ? result.json().path("notFound") : null, "x")).isNotNull();
            assertThat(result.text()).contains("NO-SUCH-0001");
        }

        @Test
        @DisplayName("Should leave out scenarios for a caller who holds only the external reviewer role")
        void redactsForExternalReviewer() throws Exception {
            // Arrange
            connect();
            final McpSyncClient external = client(owner, "EXTERNAL_REVIEWER");

            // Act
            final ToolResult result = call(external, "get_requirement", Map.of("project", ref, "requirements", WANTED));

            // Assert
            assertThat(result.json().path("found").get(0).path("text").asText()).contains("Benefit accumulation SHALL");
            assertThat(result.text()).doesNotContain("Tracked").doesNotContain("the total grows");
        }

        @Test
        @DisplayName("Should answer a non-member exactly as for a project that does not exist")
        void nonDisclosing() throws Exception {
            // Arrange
            connect();
            final McpSyncClient stranger = client(subject());

            // Act / Assert
            assertThat(call(stranger, "get_requirement", Map.of("project", ref, "requirements", WANTED)).text())
                    .isEqualTo(call(stranger, "get_requirement", Map.of("project", "no-such-project", "requirements", WANTED)).text());
        }
    }
}
