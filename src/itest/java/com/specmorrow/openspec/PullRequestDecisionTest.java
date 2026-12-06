package com.specmorrow.openspec;

import java.util.Map;
import java.util.UUID;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.ReviewApiTestClient;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.review.MentionITestFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.events.IncompleteEventPublications;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.deleteRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.findAll;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.notContaining;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("PR requirement decision source isolation")
class PullRequestDecisionTest extends BaseIntegrationTest {
    @MockitoBean GitHubInstallationTokenService tokens;
    @Autowired JdbcTemplate jdbc;
    @Autowired com.specmorrow.openspec.service.ChangeProposalClaimService proposalClaims;
    @Autowired IncompleteEventPublications publications;
    static final String DELTA = "## ADDED Requirements\n### Requirement: Profile\nThe system SHALL save.\n#### Scenario: Private scenario\n- **THEN** secret steps\n";
    static final String BODY = "{\"path\":\"changes/demo/specs/account/spec.md\",\"requirement\":\"Profile\",\"decision\":\"APPROVED\"}";

    private ReviewApiTestClient reviews() {
        return new ReviewApiTestClient(mockMvc, this::token);
    }

    private String connected(final String owner) throws Exception {
        GitHubITestFixture.stubRepository();
        when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
        final String ref = projects().createOwnedProject(owner);
        projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null).andExpect(status().isOk());
        return ref;
    }

    @Nested
    @DisplayName("listChangeDecisionHistory for PR sources")
    class History {
        @Test
        @DisplayName("Should return only the decisions recorded for the requested PR source")
        void isolatesPrHistory() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            final String head = PullRequestITestFixture.delta(DELTA);
            PullRequestITestFixture.open(1, false);
            PullRequestITestFixture.open(2, false);
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls")).willReturn(okJson("["
                    + PullRequestITestFixture.metadata(1, false, "open", false) + "," + PullRequestITestFixture.metadata(2, false, "open", false) + "]")));
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());
            reviews().recordPullRequestDecision(ref, head, owner, 1, BODY).andExpect(status().isOk());
            // Act
            final ResultActions first = reviews().listPullRequestDecisionHistory(ref, head, owner, 1, "changes/demo");
            // Assert
            first.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].decision").value("APPROVED"));
            reviews().listPullRequestDecisionHistory(ref, head, owner, 2, "changes/demo")
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        }
    }

    @Nested
    @DisplayName("recordRequirementDecision for PR sources")
    class Record {
        @Test
        @DisplayName("Should isolate identical content across PRs and make merged revisions read only")
        void isolatesPrDecisions() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            final String head = PullRequestITestFixture.delta(DELTA);
            PullRequestITestFixture.open(1, false);
            PullRequestITestFixture.open(2, false);
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls")).willReturn(okJson("["
                    + PullRequestITestFixture.metadata(1, false, "open", false) + "," + PullRequestITestFixture.metadata(2, false, "open", false) + "]")));
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());
            // Act
            final ResultActions recorded = reviews().recordPullRequestDecision(ref, head, owner, 1, BODY);
            // Assert
            recorded.andExpect(status().isOk()).andExpect(jsonPath("$.approved").value(1));
            reviews().listPullRequestReviews(ref, head, owner, 2).andExpect(status().isOk()).andExpect(jsonPath("$[0].pending").value(1));
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls")).willReturn(okJson("[]")));
            PullRequestITestFixture.detail(1, "closed", true);
            PullRequestITestFixture.detail(2, "closed", false);
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());
            reviews().recordPullRequestDecision(ref, head, owner, 1, BODY).andExpect(status().isNotFound());
            reviews().listPullRequestReviews(ref, head, owner, 1).andExpect(status().isOk()).andExpect(jsonPath("$[0].approved").value(1));
        }

        @Test
        @DisplayName("Should refuse a baseline decision on a PR source")
        void refusesBaselineOnPr() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            final String head = PullRequestITestFixture.delta(DELTA);
            PullRequestITestFixture.open(1, false);
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls")).willReturn(okJson("[" + PullRequestITestFixture.metadata(1, false, "open", false) + "]")));
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());
            // Act
            final ResultActions recorded = reviews().recordPullRequestDecision(ref, head, owner, 1,
                    "{\"path\":\"specs/project/spec.md\",\"requirement\":\"Imported\",\"decision\":\"APPROVED\"}");
            // Assert
            recorded.andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Should retain unchanged anchors after a head update and reject obsolete source writes")
        void headUpdateRetainsUnchangedAnchors() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            final String head = PullRequestITestFixture.delta(DELTA);
            PullRequestITestFixture.open(1, false);
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());
            reviews().recordPullRequestDecision(ref, head, owner, 1, BODY).andExpect(status().isOk());
            final String next = PullRequestITestFixture.delta(DELTA + "\n### Requirement: Added\nThe system SHALL add another.\n");
            final String updated = PullRequestITestFixture.metadata(1, false, "open", false);
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls")).willReturn(okJson("[" + updated + "]")));
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls/1")).willReturn(okJson(updated)));
            // Act
            final ResultActions response = openSpecs().syncOpenSpecChangePullRequests(ref, owner, null);
            // Assert
            response.andExpect(status().isOk());
            reviews().listPullRequestReviews(ref, next, owner, 1).andExpect(status().isOk()).andExpect(jsonPath("$[0].approved").value(1)).andExpect(jsonPath("$[0].pending").value(1));
            reviews().recordPullRequestDecision(ref, head, owner, 1, BODY).andExpect(status().isNotFound());
            final String third = PullRequestITestFixture.delta(DELTA.replace("SHALL save", "SHALL update"));
            final String changed = PullRequestITestFixture.metadata(1, false, "open", false);
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls")).willReturn(okJson("[" + changed + "]")));
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls/1")).willReturn(okJson(changed)));
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());
            reviews().listPullRequestReviews(ref, third, owner, 1).andExpect(status().isOk()).andExpect(jsonPath("$[0].approved").value(0)).andExpect(jsonPath("$[0].pending").value(1));
            openSpecs().getOpenSpecPullRequestRevision(ref, owner, 1, head).andExpect(status().isOk())
                    .andExpect(jsonPath("$.pullRequests[0].files[0].content").value(org.hamcrest.Matchers.containsString("SHALL save")));
        }
    }

    @Nested
    @DisplayName("recordRequirementDecision approves a fully approved PR on GitHub")
    class GitHubApproval {
        static final String REVIEWS = "/repos/acme/specs/pulls/1/reviews";
        static final String DEMO = "openspec/changes/demo/specs/account/spec.md";

        @Test
        @DisplayName("Should submit one APPROVE review naming each approver when the last requirement is approved")
        void approvesWhenLastRequirementApproved() throws Exception {
            // Arrange
            final String owner = subject();
            MentionITestFixture.stubPerson(owner, "jdoe", "Jane", "Doe", true);
            final String ref = connected(owner);
            final String head = openPr(ref, owner, Map.of(DEMO, delta("Profile", "Export")));
            reviews().recordPullRequestDecision(ref, head, owner, 1, approve("demo", "Profile")).andExpect(status().isOk());
            awaitDeliveries();
            verify(0, postRequestedFor(urlPathEqualTo(REVIEWS)));
            // Act
            final ResultActions recorded = reviews().recordPullRequestDecision(ref, head, owner, 1, approve("demo", "Export"));
            // Assert
            recorded.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"));
            awaitDeliveries();
            verify(1, postRequestedFor(urlPathEqualTo(REVIEWS))
                    .withRequestBody(matchingJsonPath("$.event", equalTo("APPROVE")))
                    .withRequestBody(matchingJsonPath("$.commit_id", equalTo(head)))
                    .withRequestBody(matchingJsonPath("$.body", containing("**demo**")))
                    .withRequestBody(matchingJsonPath("$.body", containing("- Profile: approved by Jane Doe")))
                    .withRequestBody(matchingJsonPath("$.body", containing("- Export: approved by Jane Doe")))
                    .withRequestBody(notContaining(owner)));
            assertThat(outcome(head)).isEqualTo("SUBMITTED");
        }

        @Test
        @DisplayName("Should submit no review and report no outcome when every requirement of a proposal pull request is approved (SP-K-0019)")
        void skipsProposalPullRequest() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            final String head = openPr(ref, owner, Map.of(DEMO, delta("Profile")));
            // The claim service commits on its own; the pool does not autocommit, so a bare JdbcTemplate insert would roll back.
            final long projectId = jdbc.queryForObject("select id from project where internal_ref = ?", Long.class, ref);
            final long claim = proposalClaims.claim(projectId, 1234, "demo", UUID.randomUUID().toString().replace("-", ""), owner, null).claim();
            proposalClaims.opened(claim, 1);
            try {
                // Act
                final ResultActions recorded = reviews().recordPullRequestDecision(ref, head, owner, 1, approve("demo", "Profile"));
                // Assert
                recorded.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"));
                awaitDeliveries();
                verify(0, postRequestedFor(urlPathEqualTo(REVIEWS)));
                assertThat(outcome(head)).isNull();
                reviews().getPullRequestApproval(ref, head, owner, 1).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("NONE"));
            } finally {
                // Every test here is PR 1 of repository 1234, so the row must not outlive this one.
                proposalClaims.release(claim);
            }
        }

        @Test
        @DisplayName("Should submit nothing while a requirement is pending, rejected or has changes requested")
        void waitsForEveryRequirement() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            final String head = openPr(ref, owner, Map.of(DEMO, delta("Profile", "Export", "Audit")));
            reviews().recordPullRequestDecision(ref, head, owner, 1, approve("demo", "Profile")).andExpect(status().isOk());
            reviews().recordPullRequestDecision(ref, head, owner, 1, decide("demo", "Export", "REJECTED")).andExpect(status().isOk());
            // Act
            final ResultActions recorded = reviews().recordPullRequestDecision(ref, head, owner, 1, decide("demo", "Audit", "CHANGES_REQUESTED"));
            // Assert
            recorded.andExpect(status().isOk());
            awaitDeliveries();
            verify(0, postRequestedFor(urlPathEqualTo(REVIEWS)));
            assertThat(outcome(head)).isNull();
        }

        @Test
        @DisplayName("Should approve a PR with several changes only once every change is approved, listing them all")
        void approvesAfterEveryChange() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            final String head = openPr(ref, owner, Map.of(DEMO, delta("Profile"), "openspec/changes/export/specs/account/spec.md", delta("Download")));
            reviews().recordPullRequestDecision(ref, head, owner, 1, approve("demo", "Profile")).andExpect(status().isOk());
            awaitDeliveries();
            verify(0, postRequestedFor(urlPathEqualTo(REVIEWS)));
            // Act
            final ResultActions recorded = reviews().recordPullRequestDecision(ref, head, owner, 1, approve("export", "Download"));
            // Assert
            recorded.andExpect(status().isOk());
            awaitDeliveries();
            verify(1, postRequestedFor(urlPathEqualTo(REVIEWS))
                    .withRequestBody(matchingJsonPath("$.body", containing("**demo**")))
                    .withRequestBody(matchingJsonPath("$.body", containing("**export**"))));
        }

        @Test
        @DisplayName("Should not submit a second review for a head commit that was already approved")
        void approvesHeadOnce() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            final String head = openPr(ref, owner, Map.of(DEMO, delta("Profile")));
            reviews().recordPullRequestDecision(ref, head, owner, 1, approve("demo", "Profile")).andExpect(status().isOk());
            awaitDeliveries();
            // Act
            final ResultActions recorded = reviews().recordPullRequestDecision(ref, head, owner, 1, approve("demo", "Profile"));
            // Assert
            recorded.andExpect(status().isOk());
            awaitDeliveries();
            verify(1, postRequestedFor(urlPathEqualTo(REVIEWS)));
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"closed", "moved"})
        @DisplayName("Should skip the review and keep the decision when the PR is closed or moved on GitHub")
        void skipsMovedPr(final String change) throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            final String head = openPr(ref, owner, Map.of(DEMO, delta("Profile")));
            final String remote = PullRequestITestFixture.metadata(1, false, "open", false);
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls/1")).willReturn(okJson("closed".equals(change)
                    ? remote.replace("\"state\":\"open\"", "\"state\":\"closed\"") : remote.replace(head, "0".repeat(40)))));
            // Act
            final ResultActions recorded = reviews().recordPullRequestDecision(ref, head, owner, 1, approve("demo", "Profile"));
            // Assert
            recorded.andExpect(status().isOk()).andExpect(jsonPath("$.approved").value(1));
            awaitDeliveries();
            verify(0, postRequestedFor(urlPathEqualTo(REVIEWS)));
            assertThat(outcome(head)).isEqualTo("SKIPPED");
        }

        @ParameterizedTest(name = "HTTP {0}")
        @ValueSource(ints = {403, 422})
        @DisplayName("Should record a refused review without retrying and keep the decision")
        void recordsRefusal(final int status) throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            final String head = openPr(ref, owner, Map.of(DEMO, delta("Profile")));
            stubFor(post(urlPathEqualTo(REVIEWS)).willReturn(aResponse().withStatus(status)));
            // Act
            final ResultActions recorded = reviews().recordPullRequestDecision(ref, head, owner, 1, approve("demo", "Profile"));
            // Assert
            recorded.andExpect(status().isOk()).andExpect(jsonPath("$.approved").value(1));
            awaitDeliveries();
            verify(1, postRequestedFor(urlPathEqualTo(REVIEWS)));
            assertThat(outcome(head)).isEqualTo("REFUSED");
        }

        @Test
        @DisplayName("Should keep the decision and retry the review later when GitHub fails transiently")
        void retriesTransientFailure() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            final String head = openPr(ref, owner, Map.of(DEMO, delta("Profile")));
            stubFor(post(urlPathEqualTo(REVIEWS)).willReturn(aResponse().withStatus(503)));
            // Act
            final ResultActions recorded = reviews().recordPullRequestDecision(ref, head, owner, 1, approve("demo", "Profile"));
            // Assert
            recorded.andExpect(status().isOk()).andExpect(jsonPath("$.approved").value(1));
            // One call and three bounded retries by GitHubOutboundCallService, then the listener fails.
            await(() -> findAll(postRequestedFor(urlPathEqualTo(REVIEWS))).size() == 4);
            Thread.sleep(500);
            assertThat(outcome(head)).isNull();
            assertThat(incomplete()).isPositive();
            stubFor(post(urlPathEqualTo(REVIEWS)).willReturn(okJson("{\"id\":1}")));
            publications.resubmitIncompletePublications(publication -> true);
            awaitDeliveries();
            assertThat(outcome(head)).isEqualTo("SUBMITTED");
        }

        @Test
        @DisplayName("Should leave a submitted review in place when approval is withdrawn")
        void keepsReviewWhenWithdrawn() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            final String head = openPr(ref, owner, Map.of(DEMO, delta("Profile")));
            reviews().recordPullRequestDecision(ref, head, owner, 1, approve("demo", "Profile")).andExpect(status().isOk());
            awaitDeliveries();
            // Act
            final ResultActions recorded = reviews().recordPullRequestDecision(ref, head, owner, 1, decide("demo", "Profile", "CHANGES_REQUESTED"));
            // Assert
            recorded.andExpect(status().isOk());
            awaitDeliveries();
            verify(1, postRequestedFor(urlPathEqualTo(REVIEWS)));
            verify(0, putRequestedFor(urlPathMatching("/repos/acme/specs/pulls/1/reviews/.*")));
            verify(0, deleteRequestedFor(urlPathMatching("/repos/acme/specs/pulls/1/reviews/.*")));
        }

        @Test
        @DisplayName("Should not submit a review for baseline decisions")
        void ignoresBaselineDecisions() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            stubFor(post(urlPathMatching("/repos/acme/specs/pulls/.*/reviews")).willReturn(okJson("{\"id\":1}")));
            // Act
            final ResultActions recorded = reviews().recordRequirementDecision(ref, GitHubITestFixture.SHA, owner,
                    "{\"path\":\"specs/project/spec.md\",\"requirement\":\"Imported\",\"decision\":\"APPROVED\"}");
            // Assert
            recorded.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"));
            awaitDeliveries();
            verify(0, postRequestedFor(urlPathMatching("/repos/acme/specs/pulls/.*/reviews")));
        }

        /** Opens PR 1 with {@code files} as its head, imports it and accepts reviews on it; returns the head SHA. */
        @ParameterizedTest
        @ValueSource(strings = {"archive during review", "open archived", "archive after merge", "archive between polls"})
        @DisplayName("Preserve verified approvals when a change is archived")
        void archiveReviewedChange(final String layout) throws Exception {
            final String owner = subject();
            final String ref = connected(owner);
            final String text = delta("Profile", "Export");
            final String archived = DEMO.replace("changes/demo", "changes/archive/2026-12-02-demo");
            final String initial = layout.equals("open archived") ? archived : DEMO;
            final String head = openPr(ref, owner, Map.of(initial, text));
            final String body = BODY.replace("changes/demo/specs/account/spec.md", initial.substring("openspec/".length()));
            reviews().recordPullRequestDecision(ref, head, owner, 1, body).andExpect(status().isOk());
            reviews().recordPullRequestDecision(ref, head, owner, 1, body.replace("Profile", "Export")).andExpect(status().isOk());

            String finalText = text;
            if (layout.equals("archive during review")) {
                finalText = text + "The system SHALL also export the date.";
                final String next = openPr(ref, owner, Map.of(archived, finalText));
                reviews().listPullRequestReviews(ref, next, owner, 1).andExpect(status().isOk())
                        .andExpect(jsonPath("$[0].changePath").value("changes/archive/2026-12-02-demo"))
                        .andExpect(jsonPath("$[0].approved").value(1))
                        .andExpect(jsonPath("$[0].pending").value(1));
            }
            if (layout.equals("archive between polls")) {
                PullRequestITestFixture.commit(Map.of(archived, text));
                PullRequestITestFixture.files(1, "[{\"filename\":\"" + archived + "\"}]");
            }
            final Map<String, String> applied = Map.of(archived, finalText,
                    "openspec/specs/account/spec.md", finalText.substring(finalText.indexOf("### Requirement")));
            final boolean later = layout.equals("archive after merge");
            final String merge = GitHubITestFixture.remote().commit("refs/heads/main", later ? Map.of(DEMO, text) : applied);
            final String tip = later ? GitHubITestFixture.remote().commit("refs/heads/main", applied) : merge;
            GitHubITestFixture.head(tip);
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls")).willReturn(okJson("[]")));
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls/1")).willReturn(okJson(
                    PullRequestITestFixture.metadata(1, false, "closed", true).replace("\"merged\":true",
                            "\"merged\":true,\"merge_commit_sha\":\"" + merge + "\""))));
            openSpecs().syncOpenSpecSnapshot(ref, owner, null).andExpect(status().isOk());
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());
            reviews().listBaselineReviews(ref, tip, owner).andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].approved").value(layout.equals("archive during review") ? 1 : 2))
                    .andExpect(jsonPath("$[0].requirements[0].sourcePullRequest").value(1))
                    .andExpect(jsonPath("$[0].requirements[0].decidedBy.subject").value(owner));
        }

        private String openPr(final String ref, final String owner, final Map<String, String> files) throws Exception {
            final String head = PullRequestITestFixture.commit(files);
            PullRequestITestFixture.open(1, false);
            PullRequestITestFixture.files(1, files.keySet().stream().map(path -> "{\"filename\":\"" + path + "\"}")
                    .collect(java.util.stream.Collectors.joining(",", "[", "]")));
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());
            stubFor(post(urlPathEqualTo(REVIEWS)).willReturn(okJson("{\"id\":1}")));
            return head;
        }

        /** A delta adding {@code requirements}; the random text keeps head SHAs, and so approval claims, unique per run. */
        private String delta(final String... requirements) {
            final StringBuilder delta = new StringBuilder("## ADDED Requirements\n");
            for (final String requirement : requirements) {
                delta.append("### Requirement: ").append(requirement).append("\nThe system SHALL keep ").append(UUID.randomUUID()).append(".\n\n");
            }
            return delta.toString();
        }

        private String approve(final String change, final String requirement) {
            return decide(change, requirement, "APPROVED");
        }

        private String decide(final String change, final String requirement, final String decision) {
            return "{\"path\":\"changes/" + change + "/specs/account/spec.md\",\"requirement\":\"" + requirement
                    + "\",\"decision\":\"" + decision + "\",\"reason\":\"Needs work\"}";
        }

        private String outcome(final String head) {
            return jdbc.query("select outcome from pull_request_approval where head_sha = ?", rs -> rs.next() ? rs.getString(1) : null, head);
        }

        private int incomplete() {
            return jdbc.queryForObject("select count(*) from event_publication where completion_date is null", Integer.class);
        }

        /** Listeners run after commit on another thread; every publication completes unless one failed. */
        private void awaitDeliveries() throws InterruptedException {
            await(() -> incomplete() == 0);
        }

        private void await(final java.util.function.BooleanSupplier done) throws InterruptedException {
            for (int attempt = 0; attempt < 100 && !done.getAsBoolean(); attempt++) {
                Thread.sleep(100);
            }
            assertThat(done.getAsBoolean()).isTrue();
        }
    }
}
