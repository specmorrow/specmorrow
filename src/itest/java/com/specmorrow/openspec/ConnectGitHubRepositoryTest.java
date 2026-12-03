package com.specmorrow.openspec;

import java.util.Map;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.dto.GitHubConnectionRequest;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.infra.configuration.github.GitTestRemote;
import com.specmorrow.project.ProjectITestFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("ConnectGitHubRepository")
@ExtendWith(OutputCaptureExtension.class)
class ConnectGitHubRepositoryTest extends BaseIntegrationTest {
    /** A spy, so a scenario that stubs nothing exercises the real deployment-managed App credentials. */
    @MockitoSpyBean
    private GitHubInstallationTokenService tokens;

    private String connectedProject(final String owner) throws Exception {
        GitHubITestFixture.stubRepository();
        doReturn(123L).when(tokens).installationId("test-app", "acme", "specs");
        doReturn("integration-token").when(tokens).token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
        final String ref = projects().createOwnedProject(owner);
        projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null)
                .andExpect(status().isOk());
        return ref;
    }

    @Nested
    @DisplayName("connectGitHubRepository")
    class Connect {
        @Test
        @DisplayName("Should import the initial snapshot when a project owner connects a repository")
        void importsInitialSnapshot(final CapturedOutput output) throws Exception {
            // Arrange
            GitHubITestFixture.stubRepository();
            doReturn(123L).when(tokens).installationId("test-app", "acme", "specs");
            doReturn("integration-token").when(tokens).token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);

            // Act
            final ResultActions response = projects().connectGitHubRepository(
                    ref, owner, true, GitHubITestFixture.request(), "connect-" + subject());
            final ResultActions snapshot = openSpecs().getOpenSpecSnapshot(ref, GitHubITestFixture.SHA, owner);

            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$.connected").value(true))
                    .andExpect(jsonPath("$.repositoryId").value(1234))
                    .andExpect(jsonPath("$.syncStatus").value("SYNCED"))
                    .andExpect(jsonPath("$.token").doesNotExist())
                    .andExpect(jsonPath("$.privateKey").doesNotExist())
                    .andExpect(content().string(not(containsString("integration-token"))));
            snapshot.andExpect(status().isOk())
                    .andExpect(jsonPath("$.files", hasSize(2)))
                    .andExpect(jsonPath("$.files[?(@.archived == true)]", hasSize(0)));
            org.assertj.core.api.Assertions.assertThat(output.getAll()).contains("repository=acme/specs").doesNotContain("integration-token");
        }

        @Test
        @DisplayName("Should retain a failed connection without a snapshot when the first import has no OpenSpec content")
        void persistsFailedFirstImport() throws Exception {
            // Arrange
            GitHubITestFixture.stubRepository(Map.of("README.md", "No OpenSpec content\n"));
            doReturn(123L).when(tokens).installationId("test-app", "acme", "specs");
            doReturn("integration-token").when(tokens).token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            // Act
            final ResultActions response =
                    projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null);
            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$.connected").value(true))
                    .andExpect(jsonPath("$.syncStatus").value("ERROR"))
                    .andExpect(jsonPath("$.syncError").value("No usable OpenSpec content was found"));
            openSpecs().listOpenSpecSnapshots(ref, owner).andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(0)));
        }

        @Test
        @DisplayName("Should reject the repository and keep the existing connection when the installation cannot read it")
        void rejectsInaccessibleRepository() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            doReturn(123L).when(tokens).installationId("test-app", "acme", "private");
            stubFor(get(urlPathEqualTo("/repos/acme/private")).willReturn(aResponse().withStatus(404)));
            // Act
            final ResultActions response = projects().connectGitHubRepository(
                    ref, owner, true, new GitHubConnectionRequest("test-app", "acme", "private"), null);
            // Assert
            response.andExpect(status().isBadGateway());
            projects().getGitHubConnection(ref, owner).andExpect(status().isOk())
                    .andExpect(jsonPath("$.connected").value(true))
                    .andExpect(jsonPath("$.repository").value("specs"))
                    .andExpect(jsonPath("$.syncStatus").value("SYNCED"))
                    .andExpect(jsonPath("$.lastSuccessfulCommitSha").value(GitHubITestFixture.SHA));
        }

        @Test
        @DisplayName("Should reject connection changes and keep the connection when a project member lacks management permission")
        void deniesOrdinaryMember() throws Exception {
            // Arrange
            final String owner = subject();
            final String member = subject();
            final String ref = connectedProject(owner);
            projects()
                    .addProjectMember(ref, owner, ProjectITestFixture.memberRequest(member), true)
                    .andExpect(status().isOk());
            // Act
            final ResultActions response = projects().connectGitHubRepository(
                    ref, member, false, new GitHubConnectionRequest("test-app", "acme", "other"), null);
            // Assert
            response.andExpect(status().isForbidden());
            projects().getGitHubConnection(ref, owner)
                    .andExpect(jsonPath("$.repository").value("specs"))
                    .andExpect(jsonPath("$.lastSuccessfulCommitSha").value(GitHubITestFixture.SHA));
        }

        @Test
        @DisplayName("Should fail safely without disclosing the key when the selected App credentials are invalid")
        void rejectsInvalidAppCredentials() throws Exception {
            // Arrange: application-itest.yaml configures test-app with a value that is not a usable private key.
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            // Act
            final ResultActions response =
                    projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null);
            // Assert
            response.andExpect(status().isBadGateway())
                    .andExpect(content().string(not(containsString("test-only-unused-key"))));
            projects().getGitHubConnection(ref, owner).andExpect(jsonPath("$.connected").value(false));
        }

        @Test
        @DisplayName("Should sync each project only through its own App and installation when projects use different installations")
        void separatesInstallations() throws Exception {
            // Arrange
            final String firstOwner = subject();
            final String first = connectedProject(firstOwner);
            final String other = GitTestRemote.create(GitHubITestFixture.REMOTES, "acme", "other")
                    .commit("refs/heads/main", GitHubITestFixture.FILES);
            stubFor(get(urlPathEqualTo("/repos/acme/other"))
                    .willReturn(okJson("{\"id\":5678,\"default_branch\":\"main\"}")));
            stubFor(get(urlPathEqualTo("/repos/acme/other/commits")).withQueryParam("sha", equalTo("main"))
                    .willReturn(okJson("[{\"sha\":\"" + other + "\"}]")));
            doReturn(456L).when(tokens).installationId("second-app", "acme", "other");
            doReturn("second-token").when(tokens).token(org.mockito.ArgumentMatchers.eq("second-app"), org.mockito.ArgumentMatchers.eq(456L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
            final String secondOwner = subject();
            final String second = projects().createOwnedProject(secondOwner);
            // Act
            final ResultActions response = projects().connectGitHubRepository(
                    second, secondOwner, true, new GitHubConnectionRequest("second-app", "acme", "other"), null);
            final ResultActions refreshed = openSpecs().syncOpenSpecSnapshot(second, secondOwner, null);
            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$.appId").value("second-app"))
                    .andExpect(jsonPath("$.installationId").value(456))
                    .andExpect(jsonPath("$.repositoryId").value(5678));
            refreshed.andExpect(status().isOk()).andExpect(jsonPath("$.repositoryId").value(5678));
            projects().getGitHubConnection(first, firstOwner)
                    .andExpect(jsonPath("$.appId").value("test-app"))
                    .andExpect(jsonPath("$.installationId").value(123));
            verify(tokens, never()).token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(456L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
            verify(tokens, never()).token(org.mockito.ArgumentMatchers.eq("second-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
        }
    }
}
