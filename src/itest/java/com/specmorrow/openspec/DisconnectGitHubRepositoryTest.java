package com.specmorrow.openspec;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.project.ProjectITestFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("DisconnectGitHubRepository")
class DisconnectGitHubRepositoryTest extends BaseIntegrationTest {
    @MockitoBean
    GitHubInstallationTokenService tokens;

    @Nested
    @DisplayName("disconnectGitHubRepository")
    class Disconnect {
        @Test
        @DisplayName("Should keep saved snapshots readable when the repository is disconnected")
        void retainsHistory() throws Exception {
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
                    projects()
                            .disconnectGitHubRepository(
                                    ref, owner, true, "disconnect-" + subject());
            // Assert
            response.andExpect(status().isNoContent());
            projects()
                    .getGitHubConnection(ref, owner)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.connected").value(false));
            openSpecs()
                    .getOpenSpecSnapshot(ref, GitHubITestFixture.SHA, owner)
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Should reject the disconnect and keep the connection active when a project member lacks management permission")
        void deniesOrdinaryMember() throws Exception {
            // Arrange
            GitHubITestFixture.stubRepository();
            when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
            final String owner = subject();
            final String member = subject();
            final String ref = projects().createOwnedProject(owner);
            projects()
                    .connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null)
                    .andExpect(status().isOk());
            projects()
                    .addProjectMember(ref, owner, ProjectITestFixture.memberRequest(member), true)
                    .andExpect(status().isOk());
            // Act
            final ResultActions response = projects().disconnectGitHubRepository(ref, member, false, null);
            // Assert
            response.andExpect(status().isForbidden());
            projects()
                    .getGitHubConnection(ref, owner)
                    .andExpect(jsonPath("$.connected").value(true));
        }
    }
}
