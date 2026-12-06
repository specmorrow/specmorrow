package com.specmorrow.mcp;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.openspec.GitHubITestFixture;
import com.specmorrow.openspec.SpecKnowledgeITestFixture;
import com.specmorrow.review.ReviewITestFixture;
import com.specmorrow.security.TestJwks;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.AfterEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Endpoint-level tests of the MCP tools (ADR sp-041): a real MCP client talks to the running app over HTTP with real
 * signed tokens, so the JWT decoder, the security chain and the tool schemas are all exercised.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class McpIntegrationTest extends BaseIntegrationTest {
    @MockitoBean
    protected GitHubInstallationTokenService tokens;

    @LocalServerPort
    int port;

    protected String ref;
    protected String owner;
    protected String commit;
    private final java.util.List<McpSyncClient> clients = new java.util.ArrayList<>();

    @DynamicPropertySource
    static void decoder(final DynamicPropertyRegistry registry) {
        TestJwks.register(registry);
    }

    @AfterEach
    void closeClients() {
        clients.forEach(McpSyncClient::close);
        clients.clear();
    }

    /** Syncs a project from the shared baseline and makes {@code owner} its owner. */
    protected void connect() throws Exception {
        connect(SpecKnowledgeITestFixture.baseline());
    }

    /** Like {@link #connect()}, with the demo change of the review tests added, so a change request can be recorded on its requirements. */
    protected void connectWithDemoChange() throws Exception {
        connect(withDemoChange(ReviewITestFixture.DELTA));
    }

    protected static Map<String, String> withDemoChange(final String delta) {
        final Map<String, String> files = new java.util.HashMap<>(SpecKnowledgeITestFixture.baseline());
        files.put("openspec/" + ReviewITestFixture.PATH, delta);
        return files;
    }

    protected void connect(final Map<String, String> files) throws Exception {
        commit = GitHubITestFixture.stubRepository(files);
        when(tokens.token(eq("test-app"), eq(123L), any(), any())).thenReturn("integration-token");
        owner = subject();
        ref = projects().createOwnedProject(owner);
        projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null)
                .andExpect(status().isOk());
    }

    /** An initialised MCP client for {@code subject}, with the given realm roles and the Specmorrow audience. */
    protected McpSyncClient client(final String subject, final String... roles) {
        return clientWithToken(TestJwks.token(subject, "specmorrow-api", roles));
    }

    protected McpSyncClient clientWithToken(final String bearerToken) {
        final HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport
                .builder("http://127.0.0.1:" + port)
                .endpoint("/mcp")
                .httpRequestCustomizer((request, method, endpoint, body, context) ->
                        request.header("Authorization", "Bearer " + bearerToken))
                .build();
        final McpSyncClient client = McpClient.sync(transport)
                .requestTimeout(Duration.ofSeconds(30))
                .initializationTimeout(Duration.ofSeconds(30))
                .build();
        client.initialize();
        clients.add(client);
        return client;
    }

    /** A tool result: whether the tool reported an error, and its text parsed as JSON when it is JSON. */
    protected record ToolResult(boolean error, String text, JsonNode json) { }

    protected ToolResult call(final McpSyncClient client, final String tool, final Map<String, Object> arguments) {
        final McpSchema.CallToolResult result = client.callTool(new McpSchema.CallToolRequest(tool, arguments));
        final String text = result.content().stream()
                .filter(McpSchema.TextContent.class::isInstance)
                .map(content -> ((McpSchema.TextContent) content).text())
                .reduce("", String::concat);
        JsonNode json = null;
        try {
            json = jsonMapper.readTree(text);
        } catch (final RuntimeException notJson) {
            // an error message is plain text
        }
        return new ToolResult(Boolean.TRUE.equals(result.isError()), text, json);
    }

    protected static List<String> texts(final JsonNode array, final String field) {
        final java.util.ArrayList<String> values = new java.util.ArrayList<>();
        array.forEach(node -> values.add(node.path(field).asText()));
        return values;
    }

    protected URI base() {
        return URI.create("http://127.0.0.1:" + port);
    }
}
