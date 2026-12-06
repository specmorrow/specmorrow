package com.specmorrow.mcp;

import java.util.Map;

import io.modelcontextprotocol.client.McpSyncClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ReadSpecToolTest")
class ReadSpecToolTest extends McpIntegrationTest {
    @Nested
    @DisplayName("read_spec")
    class ReadSpec {
        @Test
        @DisplayName("Should return the purpose and requirements in document order")
        void readsSmallCapability() throws Exception {
            // Arrange
            connect();

            // Act
            final ToolResult result = call(client(owner), "read_spec", Map.of("project", ref, "capability", "ri/exposure"));

            // Assert
            assertThat(texts(result.json().path("requirements"), "id")).containsExactly("RI-EX-0001", "RI-EX-0002");
            assertThat(result.json().path("partial").asBoolean()).isFalse();
        }

        @Test
        @DisplayName("Should read the largest capability in parts, each within the limit, saying where to continue")
        void readsInParts() throws Exception {
            // Arrange
            connect();
            final McpSyncClient client = client(owner);

            // Act
            final ToolResult first = call(client, "read_spec", Map.of("project", ref, "capability", "big/cap"));
            final ToolResult second = call(client, "read_spec",
                    Map.of("project", ref, "capability", "big/cap", "from", first.json().path("next").asInt()));

            // Assert
            assertThat(first.json().path("partial").asBoolean()).isTrue();
            assertThat(first.text().length()).isLessThan(130_000);
            assertThat(second.json().path("requirements").get(0).path("id").asText())
                    .isEqualTo("BIG-CA-%04d".formatted(first.json().path("next").asInt() + 1));
        }

        @Test
        @DisplayName("Should leave out scenarios for a caller who holds only the external reviewer role")
        void redactsForExternalReviewer() throws Exception {
            // Arrange
            connect();

            // Act
            final ToolResult result = call(client(owner, "EXTERNAL_REVIEWER"), "read_spec",
                    Map.of("project", ref, "capability", "mem/policy"));

            // Assert
            assertThat(result.text()).contains("Benefit accumulation SHALL").doesNotContain("the total grows");
        }

        @Test
        @DisplayName("Should answer a non-member exactly as for a project that does not exist")
        void nonDisclosing() throws Exception {
            // Arrange
            connect();
            final McpSyncClient stranger = client(subject());

            // Act / Assert
            assertThat(call(stranger, "read_spec", Map.of("project", ref, "capability", "mem/policy")).text())
                    .isEqualTo(call(stranger, "read_spec", Map.of("project", "no-such-project", "capability", "mem/policy")).text());
        }
    }
}
