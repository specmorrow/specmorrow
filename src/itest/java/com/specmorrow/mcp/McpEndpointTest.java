package com.specmorrow.mcp;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import com.specmorrow.security.TestJwks;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("McpEndpointTest")
class McpEndpointTest extends McpIntegrationTest {
    private static final List<String> READ_TOOLS = List.of("list_projects", "catalogue", "search_requirements",
            "get_requirement", "read_spec", "related", "open_changes", "check_conflicts");

    @Nested
    @DisplayName("listTools")
    class ListTools {
        @Test
        @DisplayName("Should list the read tools with strict input schemas that say spec text only")
        void listsTools() {
            // Arrange
            final McpSyncClient client = client(subject());

            // Act
            final List<McpSchema.Tool> tools = client.listTools().tools();

            // Assert
            assertThat(tools).extracting(McpSchema.Tool::name).containsAll(READ_TOOLS).contains("propose_change");
            assertThat(tools).filteredOn(tool -> READ_TOOLS.contains(tool.name()))
                    .allSatisfy(tool -> {
                        assertThat(tool.description()).contains("specification text only");
                        assertThat(tool.inputSchema()).containsEntry("additionalProperties", false);
                    });
        }
    }

    @Nested
    @DisplayName("authentication")
    class Authentication {
        private final HttpClient http = HttpClient.newHttpClient();

        @Test
        @DisplayName("Should answer an unauthenticated call with 401 and a pointer to the protected-resource metadata")
        void challenges() throws Exception {
            // Act
            final HttpResponse<String> response = http.send(HttpRequest.newBuilder(base().resolve("/mcp"))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json, text/event-stream")
                    .POST(HttpRequest.BodyPublishers.ofString("{}")).build(), HttpResponse.BodyHandlers.ofString());

            // Assert
            assertThat(response.statusCode()).isEqualTo(401);
            assertThat(response.headers().firstValue("WWW-Authenticate").orElse(""))
                    .startsWith("Bearer").contains("resource_metadata=").contains("/.well-known/oauth-protected-resource/mcp");
        }

        @Test
        @DisplayName("Should publish the protected-resource metadata without a token, naming the identity provider")
        void publishesMetadata() throws Exception {
            // Act
            final HttpResponse<String> response = http.send(HttpRequest.newBuilder(
                    base().resolve("/.well-known/oauth-protected-resource")).GET().build(), HttpResponse.BodyHandlers.ofString());

            // Assert
            assertThat(response.statusCode()).isEqualTo(200);
            final JsonNode metadata = jsonMapper.readTree(response.body());
            assertThat(metadata.path("authorization_servers").get(0).asText())
                    .isEqualTo("https://keycloak.example.com/realms/specmorrow");
        }

        @Test
        @DisplayName("Should name the /mcp resource in the metadata the challenge points to")
        void namesMcpResource() throws Exception {
            // Act
            final HttpResponse<String> response = http.send(HttpRequest.newBuilder(
                    base().resolve("/.well-known/oauth-protected-resource/mcp")).GET().build(), HttpResponse.BodyHandlers.ofString());

            // Assert
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(jsonMapper.readTree(response.body()).path("resource").asText()).isEqualTo(base() + "/mcp");
        }

        @Test
        @DisplayName("Should refuse a token issued for another audience")
        void rejectsOtherAudience() {
            // Act / Assert
            assertThatThrownBy(() -> clientWithToken(TestJwks.token("other-api"))).isInstanceOf(RuntimeException.class);
        }
    }
}
