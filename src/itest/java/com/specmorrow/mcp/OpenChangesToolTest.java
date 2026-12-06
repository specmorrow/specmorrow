package com.specmorrow.mcp;

import java.util.Map;

import io.modelcontextprotocol.client.McpSyncClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("OpenChangesToolTest")
class OpenChangesToolTest extends McpIntegrationTest {
    @Nested
    @DisplayName("open_changes")
    class OpenChanges {
        @Test
        @DisplayName("Should list an open pull request with the requirement it modifies, and filter by requirement")
        void listsAndFilters() throws Exception {
            // Arrange
            connect();
            com.specmorrow.openspec.PullRequestITestFixture.commit(Map.of("openspec/changes/demo/specs/ri/exposure/spec.md",
                    "## MODIFIED Requirements\n\n### Requirement: `RI-EX-0001` Exposure is answerable as at a date\n\nChanged.\n"));
            com.specmorrow.openspec.PullRequestITestFixture.open(42, false);
            com.specmorrow.openspec.PullRequestITestFixture.files(42,
                    "[{\"filename\":\"openspec/changes/demo/specs/ri/exposure/spec.md\"}]");
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null);
            final McpSyncClient client = client(owner);

            // Act
            final ToolResult all = call(client, "open_changes", Map.of("project", ref));
            final ToolResult hit = call(client, "open_changes", Map.of("project", ref, "requirement", "RI-EX-0001"));
            final ToolResult miss = call(client, "open_changes", Map.of("project", ref, "requirement", "RI-EX-0002"));

            // Assert
            assertThat(all.text()).contains("RI-EX-0001").contains("MODIFIED");
            assertThat(hit.text()).contains("\"number\":42");
            assertThat(miss.text()).doesNotContain("\"number\":42");
        }

        @Test
        @DisplayName("Should answer a non-member exactly as for a project that does not exist")
        void nonDisclosing() throws Exception {
            // Arrange
            connect();
            final McpSyncClient stranger = client(subject());

            // Act / Assert
            assertThat(call(stranger, "open_changes", Map.of("project", ref)).text())
                    .isEqualTo(call(stranger, "open_changes", Map.of("project", "no-such-project")).text());
        }
    }
}
