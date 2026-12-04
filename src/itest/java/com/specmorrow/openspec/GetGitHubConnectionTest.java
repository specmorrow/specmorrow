package com.specmorrow.openspec;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("GetGitHubConnection")
class GetGitHubConnectionTest extends BaseIntegrationTest {
    @MockitoBean
    GitHubInstallationTokenService tokens;

    @Nested
    @DisplayName("getGitHubConnection")
    class Get {
        @Test
        @DisplayName("Should show the repository identity and status without credentials when a repository is connected")
        void connected() throws Exception {
            // Arrange
            GitHubITestFixture.stubRepository();
            when(tokens.installationId("test-app", "acme", "specs")).thenReturn(123L);
            when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            projects()
                    .connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null)
                    .andExpect(status().isOk());
            // Act
            final ResultActions response = projects().getGitHubConnection(ref, owner);
            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$.connected").value(true))
                    .andExpect(jsonPath("$.appId").value("test-app"))
                    .andExpect(jsonPath("$.installationId").value(123))
                    .andExpect(jsonPath("$.repositoryId").value(1234))
                    .andExpect(jsonPath("$.owner").value("acme"))
                    .andExpect(jsonPath("$.repository").value("specs"))
                    .andExpect(jsonPath("$.syncStatus").value("SYNCED"))
                    .andExpect(jsonPath("$.lastSuccessfulCommitSha").value(GitHubITestFixture.SHA))
                    .andExpect(jsonPath("$.token").doesNotExist())
                    .andExpect(jsonPath("$.privateKey").doesNotExist())
                    .andExpect(content().string(not(containsString("integration-token"))))
                    .andExpect(content().string(not(containsString("test-only-unused-key"))));
        }

        @Test
        @DisplayName("Should return an unconnected state when a project member reads without a binding")
        void unconnected() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            // Act
            final ResultActions response = projects().getGitHubConnection(ref, owner);
            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$.connected").value(false))
                    .andExpect(jsonPath("$.appId").doesNotExist());
        }

        @Test
        @DisplayName("Should let an unassigned administrator read the connection and hide it from outsiders")
        void letsUnassignedAdministratorRead() throws Exception {
            // Arrange
            final String ref = projects().createOwnedProject(subject());
            // Act
            final ResultActions administrator = projects().getGitHubConnection(ref, subject(), true);
            final ResultActions outsider = projects().getGitHubConnection(ref, subject(), false);
            // Assert
            administrator.andExpect(status().isOk()).andExpect(jsonPath("$.connected").value(false));
            outsider.andExpect(status().isNotFound());
        }
    }
}
