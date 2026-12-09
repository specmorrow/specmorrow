package com.specmorrow.mcp;

import java.util.List;
import java.util.Map;

import com.specmorrow.CommentApiTestClient;
import com.specmorrow.ReviewApiTestClient;
import com.specmorrow.infra.configuration.github.GitHubClientException;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.openspec.PullRequestITestFixture;
import com.specmorrow.review.CommentITestFixture;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.delete;
import static com.github.tomakehurst.wiremock.client.WireMock.deleteRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.notContaining;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("ProposeChangeToolTest")
class ProposeChangeToolTest extends McpIntegrationTest {
    private static final String REPO = "/repos/acme/specs";
    private static final String NAME = "add-cover-limits";
    private static final String ADDED = "## ADDED Requirements\n\n### Requirement: `MEM-PO-0700` Cover is limited\n\nThe system SHALL cap cover.\n";
    private static final String MODIFIED = "## MODIFIED Requirements\n\n### Requirement: `MEM-PO-0001` Benefit accumulation applies per member\n\n"
            + "Benefit accumulation SHALL be capped. See SE-AC-0004.\n";
    private static final String GHOST = "## MODIFIED Requirements\n\n### Requirement: `MEM-PO-0777` Ghost\n\nText.\n";

    private static List<Map<String, Object>> files(final String delta) {
        return List.of(Map.of("path", "proposal.md", "content", "## Why\n\nCover needs a cap.\n"),
                Map.of("path", "specs/mem/policy/spec.md", "content", delta));
    }

    private ToolResult propose(final McpSyncClient client, final String name, final List<Map<String, Object>> files) {
        return call(client, "propose_change", Map.of("project", ref, "name", name, "files", files));
    }

    private ToolResult propose(final McpSyncClient client, final String name, final List<Map<String, Object>> files, final String changeRequest) {
        return call(client, "propose_change", Map.of("project", ref, "name", name, "files", files, "changeRequest", changeRequest));
    }

    private ReviewApiTestClient reviews() {
        return new ReviewApiTestClient(mockMvc, this::token);
    }

    private CommentApiTestClient comments() {
        return new CommentApiTestClient(mockMvc, this::token);
    }

    /** Records a change request on the demo change, which becomes the next number of the project. */
    private void requestChange() throws Exception {
        reviews().recordRequirementDecision(ref, commit, owner, CommentITestFixture.changeRequest("First", null, null)).andExpect(status().isOk());
    }

    private ResultActions threads() throws Exception {
        return comments().listChangeRequestThreads(ref, commit, owner, CommentITestFixture.CHANGE);
    }

    /** GitHub answers as for a repository where the name is free and every write succeeds. */
    private void githubAccepts(final String name) {
        stubFor(get(urlPathEqualTo(REPO + "/git/ref/heads/specmorrow/" + name)).willReturn(aResponse().withStatus(404)));
        stubFor(get(urlPathEqualTo(REPO + "/contents/openspec/changes/" + name)).willReturn(aResponse().withStatus(404)));
        stubFor(get(urlPathEqualTo(REPO + "/git/commits/" + commit)).willReturn(okJson("{\"tree\":{\"sha\":\"base-tree\"}}")));
        stubFor(post(urlPathEqualTo(REPO + "/git/trees")).willReturn(okJson("{\"sha\":\"new-tree\"}")));
        stubFor(post(urlPathEqualTo(REPO + "/git/commits")).willReturn(okJson("{\"sha\":\"new-commit\"}")));
        stubFor(post(urlPathEqualTo(REPO + "/git/refs")).willReturn(aResponse().withStatus(201).withHeader("Content-Type", "application/json").withBody("{}")));
        pullRequestOpens();
        stubFor(delete(urlPathEqualTo(REPO + "/git/refs/heads/specmorrow/" + name)).willReturn(aResponse().withStatus(204)));
    }

    private void pullRequestOpens() {
        stubFor(post(urlPathEqualTo(REPO + "/pulls")).willReturn(aResponse().withStatus(201).withHeader("Content-Type", "application/json")
                .withBody("{\"number\":77,\"html_url\":\"https://github.com/acme/specs/pull/77\"}")));
    }

    private static void nothingWritten() {
        verify(0, postRequestedFor(urlPathEqualTo(REPO + "/git/trees")));
        verify(0, postRequestedFor(urlPathEqualTo(REPO + "/git/refs")));
        verify(0, postRequestedFor(urlPathEqualTo(REPO + "/pulls")));
    }

    @Nested
    @DisplayName("tool and prompt listing")
    class Listing {
        @Test
        @DisplayName("Should list propose_change as a write tool that says spec text only, and the propose-change prompt")
        void lists() throws Exception {
            // Arrange
            final McpSyncClient client = client(subject());

            // Act
            final McpSchema.Tool tool = client.listTools().tools().stream().filter(candidate -> candidate.name().equals("propose_change"))
                    .findFirst().orElseThrow();
            final List<McpSchema.Prompt> prompts = client.listPrompts().prompts();

            // Assert
            assertThat(tool.description()).contains("Specification text only").contains("only after the user has confirmed");
            assertThat(tool.annotations().readOnlyHint()).isFalse();
            assertThat(tool.inputSchema()).containsEntry("additionalProperties", false);
            assertThat(prompts).extracting(McpSchema.Prompt::name).contains("propose-change");
        }

        @Test
        @DisplayName("Should have a prompt that asks the assistant for confirmation before it calls the tool")
        void promptRequiresConfirmation() throws Exception {
            // Arrange
            final McpSyncClient client = client(subject());

            // Act
            final String text = client.getPrompt(new McpSchema.GetPromptRequest("propose-change", Map.of("idea", "Cap the cover per member")))
                    .messages().stream().map(message -> ((McpSchema.TextContent) message.content()).text()).reduce("", String::concat);

            // Assert
            assertThat(text).contains("explicit confirmation").contains("only after the user has confirmed")
                    .contains("check_conflicts").contains("restricted data").contains("Cap the cover per member");
        }
    }

    @Nested
    @DisplayName("propose_change")
    class ProposeChange {
        @Test
        @DisplayName("Should open one pull request that adds exactly the files under the change folder and does not merge")
        void opens() throws Exception {
            // Arrange
            connect();
            githubAccepts(NAME);

            // Act
            final ToolResult result = propose(client(owner), NAME, files(ADDED));

            // Assert
            assertThat(result.error()).isFalse();
            assertThat(result.json().path("status").asText()).isEqualTo("OPENED");
            assertThat(result.json().path("pullRequest").asLong()).isEqualTo(77);
            assertThat(result.json().path("url").asText()).endsWith("/pull/77");
            verify(1, postRequestedFor(urlPathEqualTo(REPO + "/git/trees"))
                    .withRequestBody(matchingJsonPath("$.base_tree", equalTo("base-tree")))
                    .withRequestBody(matchingJsonPath("$.tree.length()", equalTo("2")))
                    .withRequestBody(matchingJsonPath("$.tree[?(@.path == 'openspec/changes/" + NAME + "/proposal.md')]"))
                    .withRequestBody(matchingJsonPath("$.tree[?(@.path == 'openspec/changes/" + NAME + "/specs/mem/policy/spec.md')]")));
            verify(1, postRequestedFor(urlPathEqualTo(REPO + "/git/refs"))
                    .withRequestBody(matchingJsonPath("$.ref", equalTo("refs/heads/specmorrow/" + NAME))));
            verify(1, postRequestedFor(urlPathEqualTo(REPO + "/pulls"))
                    .withRequestBody(matchingJsonPath("$.base", equalTo("main")))
                    .withRequestBody(matchingJsonPath("$.head", equalTo("specmorrow/" + NAME)))
                    .withRequestBody(matchingJsonPath("$.title", equalTo("docs(openspec): propose change " + NAME)))
                    .withRequestBody(matchingJsonPath("$.body", containing("Proposed in Specmorrow by")))
                    .withRequestBody(notContaining(owner)));
            verify(0, putRequestedFor(urlPathMatching(REPO + "/pulls/.*/merge")));
            org.mockito.Mockito.verify(tokens).token(eq("test-app"), anyLong(), eq("specs"), eq(GitHubInstallationTokenService.Purpose.PROPOSE_CHANGE));
        }

        @Test
        @DisplayName("Should create nothing and list the finding when the draft modifies a requirement the baseline does not define")
        void blocked() throws Exception {
            // Arrange
            connect();
            githubAccepts(NAME);

            // Act
            final ToolResult result = propose(client(owner), NAME, files(GHOST));

            // Assert
            assertThat(result.json().path("status").asText()).isEqualTo("BLOCKED");
            assertThat(result.json().path("findings").get(0).path("kind").asText()).isEqualTo("UNKNOWN_TARGET");
            nothingWritten();
        }

        @Test
        @DisplayName("Should open the pull request and name the other open pull request in its description for an advisory finding")
        void advisory() throws Exception {
            // Arrange
            connect();
            PullRequestITestFixture.commit(Map.of("openspec/changes/demo/specs/mem/policy/spec.md", MODIFIED));
            PullRequestITestFixture.open(42, false);
            PullRequestITestFixture.files(42, "[{\"filename\":\"openspec/changes/demo/specs/mem/policy/spec.md\"}]");
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null);
            githubAccepts(NAME);

            // Act
            final ToolResult result = propose(client(owner), NAME, files(MODIFIED));

            // Assert
            assertThat(result.json().path("status").asText()).isEqualTo("OPENED");
            assertThat(result.json().path("findings").get(0).path("kind").asText()).isEqualTo("CONCURRENT_CHANGE");
            verify(1, postRequestedFor(urlPathEqualTo(REPO + "/pulls"))
                    .withRequestBody(matchingJsonPath("$.body", containing("#42"))));
        }

        @Test
        @DisplayName("Should reject a file path that leaves the change folder and create nothing")
        void badPath() throws Exception {
            // Arrange
            connect();
            githubAccepts(NAME);

            // Act
            final ToolResult result = propose(client(owner), NAME, List.of(Map.of("path", "proposal.md", "content", "x"),
                    Map.of("path", "../../.github/workflows/ci.yml", "content", "x")));

            // Assert
            assertThat(result.error()).isTrue();
            assertThat(result.text()).contains("not allowed");
            nothingWritten();
        }

        @Test
        @DisplayName("Should reject files above 256 KB and create nothing")
        void oversized() throws Exception {
            // Arrange
            connect();
            githubAccepts(NAME);

            // Act
            final ToolResult result = propose(client(owner), NAME, files(ADDED + "x".repeat(257 * 1024)));

            // Assert
            assertThat(result.error()).isTrue();
            assertThat(result.text()).contains("256 KB");
            nothingWritten();
        }

        @Test
        @DisplayName("Should return the same pull request when the same files are sent again")
        void repeat() throws Exception {
            // Arrange
            connect();
            githubAccepts(NAME);
            final McpSyncClient client = client(owner);

            // Act
            final ToolResult first = propose(client, NAME, files(ADDED));
            final ToolResult second = propose(client, NAME, files(ADDED));

            // Assert
            assertThat(first.json().path("status").asText()).isEqualTo("OPENED");
            assertThat(second.json().path("status").asText()).isEqualTo("EXISTING");
            assertThat(second.json().path("pullRequest").asLong()).isEqualTo(77);
            verify(1, postRequestedFor(urlPathEqualTo(REPO + "/pulls")));
        }

        @Test
        @DisplayName("Should refuse a name already used by a proposal with other content and name its pull request")
        void nameInUseByProposal() throws Exception {
            // Arrange
            connect();
            githubAccepts(NAME);
            final McpSyncClient client = client(owner);
            propose(client, NAME, files(ADDED));

            // Act
            final ToolResult result = propose(client, NAME, files(ADDED + "\nAnd more.\n"));

            // Assert
            assertThat(result.error()).isTrue();
            assertThat(result.text()).contains("already in use").contains("#77");
            verify(1, postRequestedFor(urlPathEqualTo(REPO + "/pulls")));
        }

        @Test
        @DisplayName("Should refuse a name whose branch already exists in the repository and create nothing")
        void nameInUseOnGitHub() throws Exception {
            // Arrange
            connect();
            githubAccepts(NAME);
            stubFor(get(urlPathEqualTo(REPO + "/git/ref/heads/specmorrow/" + NAME)).willReturn(okJson("{\"ref\":\"refs/heads/specmorrow/" + NAME + "\"}")));

            // Act
            final ToolResult result = propose(client(owner), NAME, files(ADDED));

            // Assert
            assertThat(result.error()).isTrue();
            assertThat(result.text()).contains("already in use");
            nothingWritten();
        }

        @Test
        @DisplayName("Should delete the branch and allow a retry when GitHub refuses to open the pull request")
        void cleansUpAndRetries() throws Exception {
            // Arrange
            connect();
            githubAccepts(NAME);
            stubFor(post(urlPathEqualTo(REPO + "/pulls")).willReturn(aResponse().withStatus(422).withHeader("Content-Type", "application/json").withBody("{}")));
            final McpSyncClient client = client(owner);

            // Act
            final ToolResult failed = propose(client, NAME, files(ADDED));
            pullRequestOpens();
            final ToolResult retried = propose(client, NAME, files(ADDED));

            // Assert
            assertThat(failed.error()).isTrue();
            assertThat(failed.text()).contains("send the proposal again");
            verify(1, deleteRequestedFor(urlPathEqualTo(REPO + "/git/refs/heads/specmorrow/" + NAME)));
            assertThat(retried.json().path("status").asText()).isEqualTo("OPENED");
        }

        @Test
        @DisplayName("Should say the repository connection is not set up when the App has not accepted the write permissions")
        void missingPermission() throws Exception {
            // Arrange
            connect();
            githubAccepts(NAME);
            when(tokens.token(eq("test-app"), anyLong(), any(), eq(GitHubInstallationTokenService.Purpose.PROPOSE_CHANGE)))
                    .thenThrow(new GitHubClientException(422));

            // Act
            final ToolResult result = propose(client(owner), NAME, files(ADDED));

            // Assert
            assertThat(result.error()).isTrue();
            assertThat(result.text()).contains("not set up for proposals");
            nothingWritten();
        }

        @Test
        @DisplayName("Should refuse a caller who holds only the external reviewer role and create nothing")
        void externalReviewer() throws Exception {
            // Arrange
            connect();
            githubAccepts(NAME);

            // Act
            final ToolResult result = propose(client(owner, "EXTERNAL_REVIEWER"), NAME, files(ADDED));

            // Assert
            assertThat(result.error()).isTrue();
            assertThat(result.text()).contains("Only the owner or a member");
            nothingWritten();
        }

        @Test
        @DisplayName("Should refuse an administrator who has not joined the project and create nothing")
        void administratorNotJoined() throws Exception {
            // Arrange
            connect();
            githubAccepts(NAME);

            // Act
            final ToolResult result = propose(client(subject(), "ADMIN"), NAME, files(ADDED));

            // Assert
            assertThat(result.error()).isTrue();
            assertThat(result.text()).contains("Only the owner or a member");
            nothingWritten();
        }

        @Test
        @DisplayName("Should answer a non-member exactly as for a project that does not exist")
        void nonDisclosing() throws Exception {
            // Arrange
            connect();
            githubAccepts(NAME);
            final McpSyncClient stranger = client(subject());

            // Act
            final ToolResult known = propose(stranger, NAME, files(ADDED));
            final ToolResult unknown = call(stranger, "propose_change", Map.of("project", "no-such-project", "name", NAME, "files", files(ADDED)));

            // Assert
            assertThat(known.error()).isTrue();
            assertThat(known.text()).isEqualTo(unknown.text());
            nothingWritten();
        }

        @Test
        @DisplayName("Should list the proposed pull request among the open changes after the next discovery")
        void listedAfterDiscovery() throws Exception {
            // Arrange
            connect();
            githubAccepts(NAME);
            final McpSyncClient client = client(owner);
            propose(client, NAME, files(ADDED));
            PullRequestITestFixture.commit(Map.of("openspec/changes/" + NAME + "/specs/mem/policy/spec.md", ADDED));
            PullRequestITestFixture.open(77, false);
            PullRequestITestFixture.files(77, "[{\"filename\":\"openspec/changes/" + NAME + "/specs/mem/policy/spec.md\"}]");
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null);

            // Act
            final ToolResult changes = call(client, "open_changes", Map.of("project", ref));

            // Assert
            assertThat(changes.text()).contains("\"number\":77").contains("MEM-PO-0700").contains("ADDED");
        }
    }

    @Nested
    @DisplayName("propose-change prompt with a change request")
    class PromptFromChangeRequest {
        private String prompt(final Map<String, Object> arguments) {
            return client(subject()).getPrompt(new McpSchema.GetPromptRequest("propose-change", arguments))
                    .messages().stream().map(message -> ((McpSchema.TextContent) message.content()).text()).reduce("", String::concat);
        }

        @Test
        @DisplayName("Should tell the assistant to read the change request first and carry none of its content when a number is given")
        void startsFromThread() throws Exception {
            // Act
            final String text = prompt(Map.of("changeRequest", "cr-42", "idea", "Cap the cover"));

            // Assert
            assertThat(text).contains("CR-0042").contains("call get_change_request").contains("pass changeRequest CR-0042").contains("Cap the cover");
        }

        @Test
        @DisplayName("Should be the plain prompt when no number is given")
        void withoutNumber() throws Exception {
            // Act
            final String text = prompt(Map.of("idea", "Cap the cover"));

            // Assert
            assertThat(text).doesNotContain("get_change_request").contains("explicit confirmation");
        }

        @Test
        @DisplayName("Should refuse a first argument that is not a change request number and say the idea goes second")
        void refusesNonNumber() throws Exception {
            // Act / Assert
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> prompt(Map.of("changeRequest", "Cap the cover per member")))
                    .hasMessageContaining("second argument");
        }
    }

    @Nested
    @DisplayName("propose_change with a change request")
    class ProposeForChangeRequest {
        @Test
        @DisplayName("Should name the change request in the pull request and list the pull request on the thread, which stays open")
        void links() throws Exception {
            // Arrange
            connectWithDemoChange();
            requestChange();
            githubAccepts(NAME);

            // Act
            final ToolResult result = propose(client(owner), NAME, files(ADDED), "CR-0001");

            // Assert
            assertThat(result.json().path("status").asText()).isEqualTo("OPENED");
            verify(1, postRequestedFor(urlPathEqualTo(REPO + "/pulls")).withRequestBody(matchingJsonPath("$.body", containing("Answers change request CR-0001."))));
            threads().andExpect(jsonPath("$[0].number").value("CR-0001")).andExpect(jsonPath("$[0].proposals[0]").value(77))
                    .andExpect(jsonPath("$[0].proposals.length()").value(1)).andExpect(jsonPath("$[0].status").value("OPEN"));
        }

        @Test
        @DisplayName("Should post the questions and answers as a reply on the change request when it is proposed")
        void postsClarifications() throws Exception {
            // Arrange
            connectWithDemoChange();
            requestChange();
            githubAccepts(NAME);
            // Act
            final ToolResult result = call(client(owner), "propose_change", Map.of("project", ref, "name", NAME, "files", files(ADDED), "changeRequest", "CR-0001",
                    "clarifications", List.of(Map.of("question", "Per member?", "answer", "Yes"))));
            // Assert
            assertThat(result.json().path("status").asText()).isEqualTo("OPENED");
            threads().andExpect(jsonPath("$[0].messages[-1:].body").value(org.hamcrest.Matchers.contains("Questions and answers from preparing the proposal:\n\nQ: Per member?\nA: Yes")));
        }

        @Test
        @DisplayName("Should return the same pull request and add none to the thread when the same proposal is sent again")
        void repeatAddsNothing() throws Exception {
            // Arrange
            connectWithDemoChange();
            requestChange();
            githubAccepts(NAME);
            propose(client(owner), NAME, files(ADDED), "CR-0001");

            // Act
            final ToolResult again = propose(client(owner), NAME, files(ADDED), "cr-1");

            // Assert
            assertThat(again.json().path("status").asText()).isEqualTo("EXISTING");
            assertThat(again.json().path("pullRequest").asLong()).isEqualTo(77);
            verify(1, postRequestedFor(urlPathEqualTo(REPO + "/pulls")));
            threads().andExpect(jsonPath("$[0].proposals.length()").value(1));
        }

        @Test
        @DisplayName("Should refuse the same name and content for another change request as a name already in use")
        void otherChangeRequestIsNewProposal() throws Exception {
            // Arrange
            connectWithDemoChange();
            requestChange();
            requestChange();
            githubAccepts(NAME);
            propose(client(owner), NAME, files(ADDED), "CR-0001");

            // Act
            final ToolResult other = propose(client(owner), NAME, files(ADDED), "CR-0002");

            // Assert
            assertThat(other.error()).isTrue();
            assertThat(other.text()).contains("already in use");
            verify(1, postRequestedFor(urlPathEqualTo(REPO + "/pulls")));
        }

        @Test
        @DisplayName("Should create nothing and answer as for an unknown project when the number is unknown, a discussion or its thread is resolved")
        void unusableChangeRequest() throws Exception {
            // Arrange
            connectWithDemoChange();
            requestChange();
            comments().startDiscussionThread(ref, commit, owner, CommentITestFixture.discussion("Second", "Thoughts?"), null, null).andExpect(status().isOk());
            final String thread = com.jayway.jsonpath.JsonPath.<java.util.List<String>>read(
                    threads().andReturn().getResponse().getContentAsString(), "$[?(@.kind=='CHANGE_REQUEST')].ref").get(0);
            comments().updateChangeRequestThreadStatus(ref, commit, owner, thread, CommentITestFixture.status("RESOLVED"), null, null).andExpect(status().isOk());
            githubAccepts(NAME);
            final McpSyncClient client = client(owner);

            // Act
            final ToolResult unknown = propose(client, NAME, files(ADDED), "CR-0099");
            final ToolResult resolved = propose(client, NAME, files(ADDED), "CR-0001");
            final ToolResult malformed = propose(client, NAME, files(ADDED), "not a number");

            // Assert
            assertThat(unknown.error()).isTrue();
            assertThat(resolved.text()).isEqualTo(unknown.text());
            assertThat(malformed.text()).isEqualTo(unknown.text());
            nothingWritten();
        }
    }
}
