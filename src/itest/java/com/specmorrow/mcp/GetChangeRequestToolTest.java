package com.specmorrow.mcp;

import java.util.Map;

import com.specmorrow.CommentApiTestClient;
import com.specmorrow.ReviewApiTestClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static com.specmorrow.review.CommentITestFixture.QUOTE;
import static com.specmorrow.review.CommentITestFixture.SUGGESTION;
import static com.specmorrow.review.CommentITestFixture.changeRequest;
import static com.specmorrow.review.CommentITestFixture.discussion;
import static com.specmorrow.review.CommentITestFixture.reply;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("GetChangeRequestToolTest")
class GetChangeRequestToolTest extends McpIntegrationTest {
    private ReviewApiTestClient reviews() {
        return new ReviewApiTestClient(mockMvc, this::token);
    }

    private CommentApiTestClient comments() {
        return new CommentApiTestClient(mockMvc, this::token);
    }

    private ToolResult get(final McpSyncClient client, final String number) {
        return call(client, "get_change_request", Map.of("project", ref, "number", number));
    }

    private String sha() {
        return commit;
    }

    private void requestChange() throws Exception {
        reviews().recordRequirementDecision(ref, sha(), owner, changeRequest("First", QUOTE, SUGGESTION)).andExpect(status().isOk());
    }

    @Nested
    @DisplayName("tool listing")
    class Listing {
        @Test
        @DisplayName("Should list get_change_request as a read-only tool that says spec text only")
        void lists() throws Exception {
            // Arrange
            final McpSyncClient client = client(subject());

            // Act
            final McpSchema.Tool tool = client.listTools().tools().stream().filter(candidate -> candidate.name().equals("get_change_request"))
                    .findFirst().orElseThrow();

            // Assert
            assertThat(tool.annotations().readOnlyHint()).isTrue();
            assertThat(tool.description()).contains("restricted data").contains("CR-0042");
            assertThat(tool.inputSchema()).containsEntry("additionalProperties", false);
        }
    }

    @Nested
    @DisplayName("get_change_request")
    class GetChangeRequest {
        @Test
        @DisplayName("Should return the requirement, quote, suggestion, reason, replies, requester, status and outdated flag when a member asks")
        void reads() throws Exception {
            // Arrange
            connectWithDemoChange();
            requestChange();
            final String thread = com.specmorrow.review.CommentITestFixture.firstRef(comments().listChangeRequestThreads(ref, sha(), owner, "changes/demo"));
            comments().replyToChangeRequestThread(ref, sha(), owner, thread, reply("Which outcome do you mean?"), null, null).andExpect(status().isOk());

            // Act
            final ToolResult result = get(client(owner), "CR-0001");

            // Assert
            assertThat(result.error()).isFalse();
            assertThat(result.json().path("number").asText()).isEqualTo("CR-0001");
            assertThat(result.json().path("requirement").asText()).isEqualTo("First");
            assertThat(result.json().path("status").asText()).isEqualTo("OPEN");
            assertThat(result.json().path("outdated").asBoolean()).isFalse();
            assertThat(result.json().path("quote").asText()).isEqualTo(QUOTE);
            assertThat(result.json().path("suggestion").asText()).isEqualTo(SUGGESTION);
            assertThat(result.json().path("reason").asText()).isEqualTo(com.specmorrow.review.ReviewITestFixture.REASON);
            assertThat(result.json().path("requester").asText()).isNotBlank();
            assertThat(result.json().path("requestedText").asText()).contains("The system SHALL work.");
            assertThat(result.json().path("currentText").asText()).contains("The system SHALL work.");
            assertThat(result.json().path("replies").get(0).path("body").asText()).isEqualTo("Which outcome do you mean?");
            assertThat(result.json().path("proposals")).isEmpty();
        }

        @Test
        @DisplayName("Should return the same change request when the number is written with another case, prefix or padding")
        void looseNumber() throws Exception {
            // Arrange
            connectWithDemoChange();
            requestChange();
            final McpSyncClient client = client(owner);

            // Act
            final ToolResult lower = get(client, "cr-1");
            final ToolResult bare = get(client, "0001");

            // Assert
            assertThat(lower.json().path("number").asText()).isEqualTo("CR-0001");
            assertThat(bare.json().path("number").asText()).isEqualTo("CR-0001");
        }

        @Test
        @DisplayName("Should return the outdated flag with the text at request time and the current text when the requirement changed")
        void outdated() throws Exception {
            // Arrange
            connectWithDemoChange();
            requestChange();
            commit = com.specmorrow.openspec.GitHubITestFixture.stubRepository(withDemoChange(
                    com.specmorrow.review.ReviewITestFixture.DELTA.replace("SHALL work.", "SHALL change.")));
            openSpecs().syncOpenSpecSnapshot(ref, owner, null).andExpect(status().isOk());

            // Act
            final ToolResult result = get(client(owner), "CR-0001");

            // Assert
            assertThat(result.json().path("outdated").asBoolean()).isTrue();
            assertThat(result.json().path("requestedText").asText()).contains("SHALL work.");
            assertThat(result.json().path("currentText").asText()).contains("SHALL change.");
        }

        @Test
        @DisplayName("Should answer the same way for an unknown number, a caller outside the project and a discussion")
        void sameNotFound() throws Exception {
            // Arrange
            connectWithDemoChange();
            requestChange();
            comments().startDiscussionThread(ref, sha(), owner, discussion("Second", "Thoughts?"), null, null).andExpect(status().isOk());

            // Act
            final ToolResult unknown = get(client(owner), "CR-0099");
            final ToolResult outsider = get(client(subject()), "CR-0001");
            final ToolResult discussion = get(client(owner), "CR-0002");

            // Assert
            assertThat(unknown.error()).isTrue();
            assertThat(outsider.text()).isEqualTo(unknown.text());
            assertThat(discussion.text()).isEqualTo(unknown.text());
        }

        @Test
        @DisplayName("Should leave out scenarios for a caller who holds only the external reviewer role")
        void redactsForExternalReviewer() throws Exception {
            // Arrange
            connectWithDemoChange();
            requestChange();

            // Act
            final ToolResult result = get(client(owner, "EXTERNAL_REVIEWER"), "CR-0001");

            // Assert
            assertThat(result.error()).isFalse();
            assertThat(result.json().path("requestedText").asText()).contains("The system SHALL work.").doesNotContain("Scenario");
            assertThat(result.json().path("currentText").asText()).doesNotContain("Scenario");
        }
    }
}
