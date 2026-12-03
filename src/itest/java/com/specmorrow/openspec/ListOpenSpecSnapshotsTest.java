package com.specmorrow.openspec;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("ListOpenSpecSnapshots")
class ListOpenSpecSnapshotsTest extends BaseIntegrationTest {
    @MockitoBean
    GitHubInstallationTokenService tokens;

    @Nested
    @DisplayName("listOpenSpecSnapshots")
    class List {
        @Test
        @DisplayName("Should list snapshots newest first when a project has saved snapshots")
        void listsSavedSnapshot() throws Exception {
            // Arrange
            GitHubITestFixture.stubRepository();
            when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            projects()
                    .connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null)
                    .andExpect(status().isOk());
            // Act
            final ResultActions response = openSpecs().listOpenSpecSnapshots(ref, owner);
            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$", org.hamcrest.Matchers.hasSize(1)))
                    .andExpect(jsonPath("$[0].repositoryId").value(1234))
                    .andExpect(jsonPath("$[0].sourceCommitSha").value(GitHubITestFixture.SHA));
        }
    }
}
