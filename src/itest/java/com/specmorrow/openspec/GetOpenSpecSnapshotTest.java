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

@DisplayName("GetOpenSpecSnapshot")
class GetOpenSpecSnapshotTest extends BaseIntegrationTest {
    @MockitoBean
    GitHubInstallationTokenService tokens;

    @Nested
    @DisplayName("getOpenSpecSnapshot")
    class Get {
        @Test
        @DisplayName("Should return immutable file contents when the source commit exists")
        void returnsSnapshotFiles() throws Exception {
            // Arrange
            GitHubITestFixture.stubRepository();
            when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            projects()
                    .connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null)
                    .andExpect(status().isOk());
            // Act
            final ResultActions response =
                    openSpecs().getOpenSpecSnapshot(ref, GitHubITestFixture.SHA, owner);
            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$.sourceCommitSha").value(GitHubITestFixture.SHA))
                    .andExpect(jsonPath("$.files[0].content").exists())
                    .andExpect(jsonPath("$.files[0].contentHash").exists());
        }

        @Test
        @DisplayName("Should let an unassigned administrator read a saved snapshot")
        void letsUnassignedAdministratorReadSnapshot() throws Exception {
            // Arrange
            GitHubITestFixture.stubRepository();
            when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            projects()
                    .connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null)
                    .andExpect(status().isOk());
            // Act
            final ResultActions administrator =
                    openSpecs().getOpenSpecSnapshot(ref, GitHubITestFixture.SHA, subject(), true);
            final ResultActions outsider =
                    openSpecs().getOpenSpecSnapshot(ref, GitHubITestFixture.SHA, subject(), false);
            // Assert
            administrator.andExpect(status().isOk())
                    .andExpect(jsonPath("$.sourceCommitSha").value(GitHubITestFixture.SHA));
            outsider.andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Should hide snapshots when they are not saved in the project")
        void hidesUnknownSnapshot() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            // Act
            final ResultActions response =
                    openSpecs().getOpenSpecSnapshot(ref, "b".repeat(40), owner);
            // Assert
            response.andExpect(status().isNotFound());
        }
    }
}
