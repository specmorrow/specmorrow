package com.specmorrow.openspec;

import com.github.tomakehurst.wiremock.client.WireMock;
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

@DisplayName("SyncOpenSpecSnapshot")
class SyncOpenSpecSnapshotTest extends BaseIntegrationTest {
    private static final java.nio.file.Path CACHE =
            java.nio.file.Path.of(System.getProperty("user.dir"), "build", "itest-git", "cache");
    private final java.util.Map<String, String> owners = new java.util.HashMap<>();

    @MockitoBean
    GitHubInstallationTokenService tokens;

    @org.springframework.beans.factory.annotation.Autowired
    com.specmorrow.openspec.service.GitHubRepositoryBindingMutationService disconnects;

    private String connected() throws Exception {
        GitHubITestFixture.stubRepository();
        when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
        final String owner = subject();
        final String ref = projects().createOwnedProject(owner);
        projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null).andExpect(status().isOk());
        owners.put(ref, owner);
        return ref;
    }

    private String owner(final String ref) {
        return owners.get(ref);
    }

    @Nested
    @DisplayName("syncOpenSpecSnapshot")
    class Sync {
        @Test
        @DisplayName("Should reuse the snapshot when the same source commit is refreshed")
        void sameCommitIsIdempotent() throws Exception {
            // Arrange
            GitHubITestFixture.stubRepository();
            when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            projects()
                    .connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null)
                    .andExpect(status().isOk());
            // Act
            final ResultActions first =
                    openSpecs().syncOpenSpecSnapshot(ref, owner, "sync-" + subject());
            final ResultActions second =
                    openSpecs().syncOpenSpecSnapshot(ref, owner, "sync-" + subject());
            // Assert
            first.andExpect(status().isOk())
                    .andExpect(jsonPath("$.sourceCommitSha").value(GitHubITestFixture.SHA));
            second.andExpect(status().isOk())
                    .andExpect(jsonPath("$.sourceCommitSha").value(GitHubITestFixture.SHA));
            openSpecs()
                    .listOpenSpecSnapshots(ref, owner)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", org.hamcrest.Matchers.hasSize(1)));
        }

        @Test
        @DisplayName("Should save prior baselines and reuse them in a later snapshot without reading history again")
        void reusesPriorBaselinesAcrossSnapshots() throws Exception {
            // Arrange
            PriorSpecITestFixture.stubRepository();
            when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            projects()
                    .connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null)
                    .andExpect(status().isOk());
            final String next = PriorSpecITestFixture.rewriteHistory();
            // Act
            final ResultActions synced = openSpecs().syncOpenSpecSnapshot(ref, owner, null);
            // Assert: re-reading the rewritten history would find the archive in a root commit and report it unavailable.
            synced.andExpect(status().isOk()).andExpect(jsonPath("$.sourceCommitSha").value(next));
            openSpecs().getOpenSpecPriorSpecs(ref, next, PriorSpecITestFixture.ARCHIVE, owner, false)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].available").value(true))
                    .andExpect(jsonPath("$[0].content").value(PriorSpecITestFixture.BEFORE))
                    .andExpect(jsonPath("$[0].sourceCommitSha").value(PriorSpecITestFixture.PARENT));
        }

        @Test
        @DisplayName("Should not publish warm cached source when current GitHub access cannot be verified")
        void revokedAccessWithWarmCache() throws Exception {
            // Arrange
            final String ref = connected();
            final String owner = owner(ref);
            final String next = GitHubITestFixture.remote().commit("refs/heads/main",
                    java.util.Map.of("openspec/specs/project/spec.md", "### Requirement: Next\n\nThe system SHALL change.\n"));
            GitHubITestFixture.head(next);
            WireMock.stubFor(WireMock.get(WireMock.urlPathEqualTo("/repos/acme/specs"))
                    .willReturn(WireMock.aResponse().withStatus(403)));
            // Act
            final ResultActions response = openSpecs().syncOpenSpecSnapshot(ref, owner, null);
            // Assert
            response.andExpect(status().isBadGateway());
            openSpecs().listOpenSpecSnapshots(ref, owner).andExpect(jsonPath("$", org.hamcrest.Matchers.hasSize(1)))
                    .andExpect(jsonPath("$[0].sourceCommitSha").value(GitHubITestFixture.SHA));
        }

        @Test
        @DisplayName("Should not publish an in-flight import when the repository is disconnected during Git acquisition")
        void disconnectDuringAcquisitionDoesNotPublish() throws Exception {
            // Arrange
            final String ref = connected();
            final String owner = owner(ref);
            final String next = GitHubITestFixture.remote().commit("refs/heads/main",
                    java.util.Map.of("openspec/specs/project/spec.md", "### Requirement: Stale\n\nThe system SHALL wait.\n"));
            GitHubITestFixture.head(next);
            final java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
            // The first token call verifies the repository; the second starts the Git fetch. The disconnect calls the
            // operation service so it commits mid-request without nesting a MockMvc request in the in-flight sync.
            // The connected fixture leaves the installation id unstubbed, so match any id.
            when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                    .thenAnswer(invocation -> {
                        if (calls.incrementAndGet() == 2) {
                            disconnects.disconnect(ref, owner, true, null);
                        }
                        return "integration-token";
                    });
            // Act
            final ResultActions response = openSpecs().syncOpenSpecSnapshot(ref, owner, null);
            // Assert
            response.andExpect(status().isNotFound());
            org.assertj.core.api.Assertions.assertThat(calls.get()).isGreaterThanOrEqualTo(2);
            projects().getGitHubConnection(ref, owner).andExpect(jsonPath("$.connected").value(false));
            openSpecs().getOpenSpecSnapshot(ref, next, owner).andExpect(status().isNotFound());
            openSpecs().getOpenSpecSnapshot(ref, GitHubITestFixture.SHA, owner).andExpect(status().isOk());
        }

        @Test
        @DisplayName("Should make a new snapshot current and keep the prior one readable when the repository was updated")
        void refreshAfterUpdate() throws Exception {
            // Arrange
            final String ref = connected();
            final String owner = owner(ref);
            final String next = GitHubITestFixture.remote().commit("refs/heads/main",
                    java.util.Map.of("openspec/specs/project/spec.md", "### Requirement: Next\n\nThe system SHALL change.\n"));
            GitHubITestFixture.head(next);
            // Act
            final ResultActions response = openSpecs().syncOpenSpecSnapshot(ref, owner, null);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.sourceCommitSha").value(next));
            projects().getGitHubConnection(ref, owner).andExpect(jsonPath("$.lastSuccessfulCommitSha").value(next));
            openSpecs().listOpenSpecSnapshots(ref, owner).andExpect(jsonPath("$", org.hamcrest.Matchers.hasSize(2)))
                    .andExpect(jsonPath("$[0].sourceCommitSha").value(next));
            openSpecs().getOpenSpecSnapshot(ref, GitHubITestFixture.SHA, owner).andExpect(status().isOk())
                    .andExpect(jsonPath("$.files[?(@.path == 'specs/project/spec.md')].content")
                            .value(GitHubITestFixture.FILES.get("openspec/specs/project/spec.md")))
                    .andExpect(jsonPath("$.files[?(@.path == 'changes/demo/proposal.md')]",
                            org.hamcrest.Matchers.hasSize(1)));
        }

        @Test
        @DisplayName("Should report a failure and keep the last snapshot when GitHub is unavailable")
        void githubUnavailableRetainsSnapshot() throws Exception {
            // Arrange
            final String ref = connected();
            final String owner = owner(ref);
            WireMock.stubFor(WireMock.get(WireMock.urlPathEqualTo("/repos/acme/specs"))
                    .willReturn(WireMock.aResponse().withStatus(503)));
            // Act
            final ResultActions response = openSpecs().syncOpenSpecSnapshot(ref, owner, null);
            // Assert
            response.andExpect(status().isBadGateway());
            projects().getGitHubConnection(ref, owner)
                    .andExpect(jsonPath("$.syncStatus").value("ERROR"))
                    .andExpect(jsonPath("$.lastSuccessfulCommitSha").value(GitHubITestFixture.SHA));
            openSpecs().listOpenSpecSnapshots(ref, owner).andExpect(jsonPath("$", org.hamcrest.Matchers.hasSize(1)));
            openSpecs().getOpenSpecSnapshot(ref, GitHubITestFixture.SHA, owner).andExpect(status().isOk())
                    .andExpect(jsonPath("$.files", org.hamcrest.Matchers.hasSize(2)));
        }

        @Test
        @DisplayName("Should normalize every supported root and keep archive state when the repository uses alternative roots")
        void importsSupportedRoots() throws Exception {
            // Arrange
            final String ref = connected();
            final String owner = owner(ref);
            final String next = GitHubITestFixture.remote().commit("refs/heads/main", java.util.Map.of(
                    "specs/root/spec.md", "### Requirement: Root\n\nThe system SHALL read root specs.\n",
                    "changes/active/proposal.md", "## Why\n\nActive.\n",
                    "changes/archive/first/proposal.md", "## Why\n\nFirst.\n",
                    "openspec/archive/second/proposal.md", "## Why\n\nSecond.\n",
                    "README.md", "Ignored.\n"));
            GitHubITestFixture.head(next);
            // Act
            final ResultActions response = openSpecs().syncOpenSpecSnapshot(ref, owner, null);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.sourceCommitSha").value(next));
            openSpecs().getOpenSpecSnapshot(ref, next, owner).andExpect(status().isOk())
                    .andExpect(jsonPath("$.files[*].path", org.hamcrest.Matchers.containsInAnyOrder(
                            "specs/root/spec.md", "changes/active/proposal.md",
                            "changes/archive/first/proposal.md", "archive/second/proposal.md")))
                    .andExpect(jsonPath("$.files[?(@.archived == true)].path", org.hamcrest.Matchers.containsInAnyOrder(
                            "changes/archive/first/proposal.md", "archive/second/proposal.md")));
        }

        @Test
        @DisplayName("Should save files from the verified commit only when the branch advances during retrieval")
        void movingBranchUsesOneCommit() throws Exception {
            // Arrange
            final String ref = connected();
            final String owner = owner(ref);
            final String verified = GitHubITestFixture.remote().commit("refs/heads/main",
                    java.util.Map.of("openspec/specs/project/spec.md", "### Requirement: Verified\n\nThe system SHALL pin.\n"));
            GitHubITestFixture.remote().commit("refs/heads/main",
                    java.util.Map.of("openspec/specs/project/spec.md", "### Requirement: Later\n\nThe system SHALL move.\n",
                            "openspec/specs/later/spec.md", "### Requirement: Later\n\nThe system SHALL move.\n"));
            GitHubITestFixture.head(verified);
            // Act
            final ResultActions response = openSpecs().syncOpenSpecSnapshot(ref, owner, null);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.sourceCommitSha").value(verified));
            openSpecs().getOpenSpecSnapshot(ref, verified, owner).andExpect(status().isOk())
                    .andExpect(jsonPath("$.files", org.hamcrest.Matchers.hasSize(1)))
                    .andExpect(jsonPath("$.files[0].content").value("### Requirement: Verified\n\nThe system SHALL pin.\n"));
        }

        @Test
        @DisplayName("Should keep the last snapshot when a refresh contains a recognized symlink")
        void invalidRefreshRetainsSnapshot() throws Exception {
            // Arrange
            final String ref = connected();
            final String owner = owner(ref);
            final java.util.Map<String, Object> files = new java.util.HashMap<>(GitHubITestFixture.FILES);
            files.put("openspec/specs/linked/spec.md",
                    new com.specmorrow.infra.configuration.github.GitTestRemote.Symlink("../project/spec.md"));
            GitHubITestFixture.head(GitHubITestFixture.remote().commit("refs/heads/main", files));
            // Act
            final ResultActions response = openSpecs().syncOpenSpecSnapshot(ref, owner, null);
            // Assert
            response.andExpect(status().is4xxClientError());
            projects().getGitHubConnection(ref, owner).andExpect(jsonPath("$.syncStatus").value("ERROR"));
            openSpecs().getOpenSpecSnapshot(ref, GitHubITestFixture.SHA, owner).andExpect(status().isOk())
                    .andExpect(jsonPath("$.files", org.hamcrest.Matchers.hasSize(2)));
        }

        @Test
        @DisplayName("Should serve saved snapshots from the database after the Git cache is deleted and rebuild it on sync")
        void readsAfterCacheLoss() throws Exception {
            // Arrange
            final String ref = connected();
            final String owner = owner(ref);
            com.specmorrow.infra.configuration.github.GitTestRemote.delete(CACHE);
            // Act
            final ResultActions saved = openSpecs().getOpenSpecSnapshot(ref, GitHubITestFixture.SHA, owner);
            // Assert
            saved.andExpect(status().isOk()).andExpect(jsonPath("$.files", org.hamcrest.Matchers.hasSize(2)));
            openSpecs().syncOpenSpecSnapshot(ref, owner, null).andExpect(status().isOk())
                    .andExpect(jsonPath("$.sourceCommitSha").value(GitHubITestFixture.SHA));
        }

        @Test
        @DisplayName("Should store current specs, active changes and archived changes from the Git revision")
        void storesCompleteRevision() throws Exception {
            // Arrange
            PriorSpecITestFixture.stubRepository();
            when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            // Act
            projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null).andExpect(status().isOk());
            // Assert
            openSpecs().getOpenSpecSnapshot(ref, PriorSpecITestFixture.SHA, owner).andExpect(status().isOk())
                    .andExpect(jsonPath("$.files", org.hamcrest.Matchers.hasSize(3)))
                    .andExpect(jsonPath("$.files[?(@.archived == true)]", org.hamcrest.Matchers.hasSize(2)));
        }

        @Test
        @DisplayName("Should return not found when the project has no GitHub repository")
        void requiresConnection() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            // Act
            final ResultActions response = openSpecs().syncOpenSpecSnapshot(ref, owner, null);
            // Assert
            response.andExpect(status().isNotFound());
        }
    }
}
