package com.specmorrow.mcp;

import java.util.Map;

import io.modelcontextprotocol.client.McpSyncClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("RelatedToolTest")
class RelatedToolTest extends McpIntegrationTest {
    @Nested
    @DisplayName("related")
    class Related {
        @Test
        @DisplayName("Should return direct neighbours with text and further ones without")
        void depthTwo() throws Exception {
            // Arrange
            connect();

            // Act
            final ToolResult direct = call(client(owner), "related", Map.of("project", ref, "id", "SE-AC-0004", "depth", 2));
            final ToolResult twoHops = call(client(owner), "related", Map.of("project", ref, "id", "MEM-PO-0001", "depth", 2));

            // Assert
            assertThat(texts(direct.json().path("related"), "id")).containsExactlyInAnyOrder("MEM-PO-0001", "MEM-PO-0010");
            direct.json().path("related").forEach(neighbour -> assertThat(neighbour.path("text").asText()).isNotBlank());
            twoHops.json().path("related").forEach(neighbour -> {
                if (neighbour.path("distance").asInt() == 2) {
                    assertThat(neighbour.path("text").isMissingNode() || neighbour.path("text").isNull()).isTrue();
                }
            });
        }

        @Test
        @DisplayName("Should reject a depth above 2 and return nothing")
        void rejectsDepthThree() throws Exception {
            // Arrange
            connect();

            // Act
            final ToolResult result = call(client(owner), "related", Map.of("project", ref, "id", "SE-AC-0004", "depth", 3));

            // Assert
            assertThat(result.error()).isTrue();
            assertThat(result.text()).contains("depth");
        }

        @Test
        @DisplayName("Should answer a non-member exactly as for a project that does not exist")
        void nonDisclosing() throws Exception {
            // Arrange
            connect();
            final McpSyncClient stranger = client(subject());

            // Act / Assert
            assertThat(call(stranger, "related", Map.of("project", ref, "id", "SE-AC-0004")).text())
                    .isEqualTo(call(stranger, "related", Map.of("project", "no-such-project", "id", "SE-AC-0004")).text());
        }
    }
}
