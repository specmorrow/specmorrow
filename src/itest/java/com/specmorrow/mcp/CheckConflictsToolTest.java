package com.specmorrow.mcp;

import java.util.List;
import java.util.Map;

import io.modelcontextprotocol.client.McpSyncClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("CheckConflictsToolTest")
class CheckConflictsToolTest extends McpIntegrationTest {
    private static List<Map<String, Object>> draft(final String capability, final String delta) {
        return List.of(Map.of("capability", capability, "content", delta));
    }

    @Nested
    @DisplayName("check_conflicts")
    class CheckConflicts {
        @Test
        @DisplayName("Should report an unknown target in a draft, naming the requirement and capability")
        void unknownTarget() throws Exception {
            // Arrange
            connect();

            // Act
            final ToolResult result = call(client(owner), "check_conflicts", Map.of("project", ref, "drafts",
                    draft("mem/policy", "## MODIFIED Requirements\n\n### Requirement: `MEM-PO-0777` Ghost\n\nText.\n")));

            // Assert
            assertThat(result.json().path("findings")).hasSize(1);
            assertThat(result.json().path("findings").get(0).path("kind").asText()).isEqualTo("UNKNOWN_TARGET");
            assertThat(result.json().path("findings").get(0).path("requirement").asText()).isEqualTo("MEM-PO-0777");
        }

        @Test
        @DisplayName("Should return no findings for a clean draft and name the baseline commit it checked")
        void clean() throws Exception {
            // Arrange
            connect();

            // Act
            final ToolResult result = call(client(owner), "check_conflicts", Map.of("project", ref, "drafts",
                    draft("mem/policy", "## ADDED Requirements\n\n### Requirement: `MEM-PO-0600` Fresh\n\nSee SE-AC-0004.\n")));

            // Assert
            assertThat(result.json().path("findings")).isEmpty();
            assertThat(result.json().path("baselineCommit").asText()).isEqualTo(commit);
        }

        @Test
        @DisplayName("Should check the delta of an open pull request by its number")
        void checksPullRequest() throws Exception {
            // Arrange
            connect();
            com.specmorrow.openspec.PullRequestITestFixture.commit(Map.of("openspec/changes/demo/specs/mem/policy/spec.md",
                    "## MODIFIED Requirements\n\n### Requirement: `MEM-PO-0888` Ghost\n\nText.\n"));
            com.specmorrow.openspec.PullRequestITestFixture.open(42, false);
            com.specmorrow.openspec.PullRequestITestFixture.files(42,
                    "[{\"filename\":\"openspec/changes/demo/specs/mem/policy/spec.md\"}]");
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null);

            // Act
            final ToolResult result = call(client(owner), "check_conflicts", Map.of("project", ref, "pullRequest", 42));

            // Assert
            assertThat(result.json().path("findings").get(0).path("kind").asText()).isEqualTo("UNKNOWN_TARGET");
        }

        @Test
        @DisplayName("Should reject a draft larger than 256 KB without partial findings")
        void rejectsOversize() throws Exception {
            // Arrange
            connect();

            // Act
            final ToolResult result = call(client(owner), "check_conflicts", Map.of("project", ref, "drafts",
                    draft("mem/policy", "## ADDED Requirements\n\n### Requirement: Big\n\n" + "x".repeat(257 * 1024))));

            // Assert
            assertThat(result.error()).isTrue();
            assertThat(result.text()).doesNotContain("findings");
        }

        @Test
        @DisplayName("Should answer a non-member exactly as for a project that does not exist")
        void nonDisclosing() throws Exception {
            // Arrange
            connect();
            final McpSyncClient stranger = client(subject());
            final List<Map<String, Object>> drafts = draft("mem/policy", "## ADDED Requirements\n\n### Requirement: A\n\nT.\n");

            // Act / Assert
            assertThat(call(stranger, "check_conflicts", Map.of("project", ref, "drafts", drafts)).text())
                    .isEqualTo(call(stranger, "check_conflicts", Map.of("project", "no-such-project", "drafts", drafts)).text());
        }
    }
}
