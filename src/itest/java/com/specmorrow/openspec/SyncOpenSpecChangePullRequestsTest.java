package com.specmorrow.openspec;

import java.time.Duration;
import java.time.Instant;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.openspec.repository.GitHubRepositoryBindingRepository;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("SyncOpenSpecChangePullRequests")
class SyncOpenSpecChangePullRequestsTest extends BaseIntegrationTest {
    @MockitoBean
    GitHubInstallationTokenService tokens;
    @Autowired
    LockProvider locks;
    @Autowired
    GitHubRepositoryBindingRepository bindings;
    @Autowired
    com.specmorrow.project.service.ProjectAccessService access;

    private String connected(final String owner) throws Exception {
        GitHubITestFixture.stubRepository();
        when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
        final String ref = projects().createOwnedProject(owner);
        projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null).andExpect(status().isOk());
        return ref;
    }

    @Nested
    @DisplayName("syncOpenSpecChangePullRequests")
    class Sync {
        @Test
        @DisplayName("Should import PRs when GitHub responds slower than the default one-second time limit")
        void slowGitHubResponse() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            PullRequestITestFixture.open(42, false);
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls"))
                    .willReturn(okJson("[" + PullRequestITestFixture.metadata(42, false, "open", false) + "]")
                            .withFixedDelay(1500)));
            // Act
            final ResultActions response = openSpecs().syncOpenSpecChangePullRequests(ref, owner, null);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.pullRequests[0].number").value(42));
        }

        @Test
        @DisplayName("Should import exact draft PR content without altering baseline and replay the original outcome")
        void importsAndReplays() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            PullRequestITestFixture.open(42, true);
            final String key = subject();
            // Act
            final ResultActions first = openSpecs().syncOpenSpecChangePullRequests(ref, owner, key);
            PullRequestITestFixture.open(43, false);
            final ResultActions replay = openSpecs().syncOpenSpecChangePullRequests(ref, owner, key);
            // Assert
            first.andExpect(status().isOk()).andExpect(jsonPath("$.available").value(true))
                    .andExpect(jsonPath("$.pullRequests[0].number").value(42))
                    .andExpect(jsonPath("$.pullRequests[0].draft").value(true))
                    .andExpect(jsonPath("$.pullRequests[0].files.length()").value(1))
                    .andExpect(jsonPath("$.pullRequests[0].files[0].path").value("changes/demo/proposal.md"));
            replay.andExpect(status().isOk()).andExpect(jsonPath("$.pullRequests[0].number").value(42));
            openSpecs().listOpenSpecSnapshots(ref, owner).andExpect(jsonPath("$.length()").value(1));
        }

        @Test
        @DisplayName("Should preserve the last collection when GitHub permissions fail and permit retry with the failed key")
        void failureRetainsCollection() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            PullRequestITestFixture.open(42, false);
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls")).willReturn(aResponse().withStatus(403)));
            final String key = subject();
            // Act
            final ResultActions failure = openSpecs().syncOpenSpecChangePullRequests(ref, owner, key);
            // Assert
            failure.andExpect(status().isBadGateway());
            openSpecs().listOpenSpecChangePullRequests(ref, owner, false).andExpect(jsonPath("$.available").value(true))
                    .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("HTTP 403"))).andExpect(jsonPath("$.pullRequests[0].number").value(42));
            PullRequestITestFixture.open(42, false);
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, key).andExpect(status().isOk());
        }

        @Test
        @DisplayName("Should reconcile merged PR history without inventing archived files")
        void closesPr() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            PullRequestITestFixture.open(42, false);
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls")).willReturn(okJson("[]")));
            PullRequestITestFixture.detail(42, "closed", true);
            // Act
            final ResultActions response = openSpecs().syncOpenSpecChangePullRequests(ref, owner, null);
            // Assert
            response.andExpect(status().isOk());
            openSpecs().listOpenSpecChangePullRequests(ref, owner, false).andExpect(jsonPath("$.pullRequests.length()").value(0));
            openSpecs().listOpenSpecChangePullRequests(ref, owner, true).andExpect(jsonPath("$.pullRequests[0].state").value("MERGED"));
        }

        @Test
        @DisplayName("Should not request a PR again once its merged state is recorded")
        void settledPrIsNotRequested() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            PullRequestITestFixture.open(42, false);
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls")).willReturn(okJson("[]")));
            PullRequestITestFixture.detail(42, "closed", true);
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());
            com.github.tomakehurst.wiremock.client.WireMock.resetAllRequests();
            // Act
            final ResultActions response = openSpecs().syncOpenSpecChangePullRequests(ref, owner, null);
            // Assert
            response.andExpect(status().isOk());
            com.github.tomakehurst.wiremock.client.WireMock.verify(0,
                    com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor(urlPathEqualTo("/repos/acme/specs/pulls/42")));
            openSpecs().listOpenSpecChangePullRequests(ref, owner, true).andExpect(jsonPath("$.pullRequests[0].state").value("MERGED"));
        }

        @Test
        @DisplayName("Should mark a PR beyond GitHub's changed-file limit and still publish the other PR")
        void isolatesTooLargePr() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            PullRequestITestFixture.open(42, false);
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls")).willReturn(okJson("[" + PullRequestITestFixture.metadata(80, false, "open", false)
                    + "," + PullRequestITestFixture.metadata(42, false, "open", false) + "]")));
            PullRequestITestFixture.files(80, java.util.Collections.nCopies(100, "{\"filename\":\"openspec/changes/big/proposal.md\"}")
                    .stream().collect(java.util.stream.Collectors.joining(",", "[", "]")));
            // Act
            final ResultActions response = openSpecs().syncOpenSpecChangePullRequests(ref, owner, null);
            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$.pullRequests[?(@.number == 42)].error").value(org.hamcrest.Matchers.empty()))
                    .andExpect(jsonPath("$.pullRequests[?(@.number == 42)].files.length()").value(1))
                    .andExpect(jsonPath("$.pullRequests[?(@.number == 80)].error").value(org.hamcrest.Matchers.contains(org.hamcrest.Matchers.containsString("changed-file limit"))));
            org.mockito.Mockito.verify(tokens).token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.anyLong(),
                    org.mockito.ArgumentMatchers.eq("specs"), org.mockito.ArgumentMatchers.eq(GitHubInstallationTokenService.Purpose.READ_PULL_REQUESTS));
        }

        @Test
        @DisplayName("Should return in progress when another node owns the binding lock")
        void lockContention() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            final Long bindingId = bindings.findByProjectAndDeletedAtAfter(access.requireAccess(ref, owner), Instant.now()).orElseThrow().getId();
            final SimpleLock lock = locks.lock(new LockConfiguration(Instant.now(), "github-change-pr-sync-" + bindingId, Duration.ofMinutes(10), Duration.ZERO)).orElseThrow();
            try {
                // Act
                final ResultActions response = openSpecs().syncOpenSpecChangePullRequests(ref, owner, null);
                // Assert
                response.andExpect(status().isConflict());
            } finally {
                lock.unlock();
            }
        }

        @Test
        @DisplayName("Should deny missing and inaccessible scope without disclosing a saved idempotency key")
        void scopeChecks() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            PullRequestITestFixture.open(42, false);
            final String key = subject();
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, key).andExpect(status().isOk());
            // Act
            final ResultActions outsider = openSpecs().syncOpenSpecChangePullRequests(ref, subject(), key);
            // Assert
            outsider.andExpect(status().isNotFound());
            openSpecs().syncOpenSpecChangePullRequests("missing", owner, key).andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Should enumerate all PR pages while excluding unrelated changes")
        void paginatesRemotePrs() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            final String firstPage = java.util.stream.LongStream.rangeClosed(1, 100)
                    .mapToObj(number -> PullRequestITestFixture.metadata(number, false, "open", false)).collect(java.util.stream.Collectors.joining(",", "[", "]"));
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls")).withQueryParam("page", com.github.tomakehurst.wiremock.client.WireMock.equalTo("1")).willReturn(okJson(firstPage)));
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls")).withQueryParam("page", com.github.tomakehurst.wiremock.client.WireMock.equalTo("2"))
                    .willReturn(okJson("[" + PullRequestITestFixture.metadata(101, true, "open", false) + "]")));
            stubFor(get(com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching("/repos/acme/specs/pulls/[0-9]+/files")).willReturn(okJson("[{\"filename\":\"docs/old/proposal.md\"}]")));
            PullRequestITestFixture.files(101, "[{\"filename\":\"openspec/changes/demo/proposal.md\"}]");
            PullRequestITestFixture.ref(101, PullRequestITestFixture.head());
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls/101")).willReturn(okJson(PullRequestITestFixture.metadata(101, true, "open", false).replace("\"main\"", "\"release\""))));
            // Act
            final ResultActions response = openSpecs().syncOpenSpecChangePullRequests(ref, owner, null);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.pullRequests.length()").value(1))
                    .andExpect(jsonPath("$.pullRequests[0].number").value(101)).andExpect(jsonPath("$.pullRequests[0].draft").value(true))
                    .andExpect(jsonPath("$.pullRequests[0].baseRef").value("release"));
        }

        @Test
        @DisplayName("Should list a PR whose head changes before publication with an error and no files")
        void changedHeadDoesNotPublish() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            PullRequestITestFixture.open(42, false);
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls/42")).willReturn(okJson(PullRequestITestFixture.metadata(42, false, "open", false).replace(GitHubITestFixture.SHA, "b".repeat(40)))));
            // Act
            final ResultActions response = openSpecs().syncOpenSpecChangePullRequests(ref, owner, null);
            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$.error").doesNotExist())
                    .andExpect(jsonPath("$.pullRequests[0].number").value(42))
                    .andExpect(jsonPath("$.pullRequests[0].files.length()").value(0))
                    .andExpect(jsonPath("$.pullRequests[0].error").value(org.hamcrest.Matchers.containsString("changed during discovery")));
        }

        @Test
        @DisplayName("Should defer requests until GitHub Retry-After instead of immediately retrying")
        void honorsRateLimit() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls")).willReturn(aResponse().withStatus(429).withHeader("Retry-After", "3600")));
            // Act
            final ResultActions response = openSpecs().syncOpenSpecChangePullRequests(ref, owner, null);
            // Assert
            response.andExpect(status().isBadGateway());
            openSpecs().listOpenSpecChangePullRequests(ref, owner, false).andExpect(jsonPath("$.retryAfter").isNotEmpty());
            PullRequestITestFixture.open(42, false);
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isBadGateway());
        }

        @Test
        @DisplayName("Should treat a 403 with Retry-After as a rate limit and wait for it")
        void honorsSecondaryRateLimit() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls")).willReturn(aResponse().withStatus(403).withHeader("Retry-After", "3600")));
            // Act
            final ResultActions response = openSpecs().syncOpenSpecChangePullRequests(ref, owner, null);
            // Assert
            response.andExpect(status().isBadGateway());
            openSpecs().listOpenSpecChangePullRequests(ref, owner, false).andExpect(jsonPath("$.retryAfter").isNotEmpty())
                    .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("rate limit")));
            com.github.tomakehurst.wiremock.client.WireMock.resetAllRequests();
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isBadGateway());
            com.github.tomakehurst.wiremock.client.WireMock.verify(0,
                    com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor(urlPathEqualTo("/repos/acme/specs/pulls")));
        }

        private ResultActions readAsExternal(final String ref, final String owner) throws Exception {
            return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/projects/{ref}/openspec/pull-requests", ref)
                    .with(token(owner, false).authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_EXTERNAL_REVIEWER"))));
        }

        @Test
        @DisplayName("Should redact scenario content at the PR API boundary for external reviewers")
        void externalReviewerRedaction() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            PullRequestITestFixture.delta(PullRequestDecisionTest.DELTA);
            PullRequestITestFixture.open(42, false);
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());
            // Act
            final ResultActions response = readAsExternal(ref, owner);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.pullRequests[0].files[0].content").value(org.hamcrest.Matchers.containsString("Requirement: Profile")))
                    .andExpect(jsonPath("$.pullRequests[0].files[0].content").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Private scenario"))))
                    .andExpect(jsonPath("$.pullRequests[0].files[0].content").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("secret steps"))));
        }

        @Test
        @DisplayName("Should keep a PR's saved version with an error when its head ref is inaccessible or differs from its metadata")
        void incompleteHeadRetainsData() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            PullRequestITestFixture.open(42, false);
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());
            GitHubITestFixture.remote().deleteRef("refs/pull/42/head");
            // Act
            final ResultActions inaccessible = openSpecs().syncOpenSpecChangePullRequests(ref, owner, null);
            // Assert
            inaccessible.andExpect(status().isOk());
            openSpecs().listOpenSpecChangePullRequests(ref, owner, false).andExpect(jsonPath("$.pullRequests[0].number").value(42))
                    .andExpect(jsonPath("$.pullRequests[0].files.length()").value(1))
                    .andExpect(jsonPath("$.pullRequests[0].error").value(org.hamcrest.Matchers.containsString("HTTP")));
            PullRequestITestFixture.ref(42, GitHubITestFixture.remote().commit(java.util.List.of(), java.util.Map.of("x.md", "other\n")));
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());
            openSpecs().listOpenSpecChangePullRequests(ref, owner, false).andExpect(jsonPath("$.pullRequests[0].number").value(42))
                    .andExpect(jsonPath("$.pullRequests[0].files.length()").value(1))
                    .andExpect(jsonPath("$.error").doesNotExist())
                    .andExpect(jsonPath("$.pullRequests[0].error").value(org.hamcrest.Matchers.containsString("changed during discovery")));
        }

        @Test
        @DisplayName("Should honor renamed paths and omit wholly deleted directories")
        void renamesAndDeletedDirectories() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            PullRequestITestFixture.open(42, false);
            PullRequestITestFixture.files(42, "[{\"filename\":\"notes.md\",\"previous_filename\":\"openspec/changes/demo/proposal.md\"}]");
            // Act
            final ResultActions renamed = openSpecs().syncOpenSpecChangePullRequests(ref, owner, null);
            // Assert
            renamed.andExpect(status().isOk()).andExpect(jsonPath("$.pullRequests.length()").value(1));
            PullRequestITestFixture.files(42, "[{\"filename\":\"openspec/changes/deleted/proposal.md\",\"status\":\"removed\"}]");
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk()).andExpect(jsonPath("$.pullRequests.length()").value(0));
        }
    }
}
