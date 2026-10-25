package com.specmorrow.openspec;

import java.util.Map;
import java.util.UUID;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.ReviewApiTestClient;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("PR requirement decision source isolation")
class PullRequestDecisionTest extends BaseIntegrationTest {
    @MockitoBean GitHubInstallationTokenService tokens;
    static final String DELTA = "## ADDED Requirements\n### Requirement: Profile\nThe system SHALL save.\n#### Scenario: Private scenario\n- **THEN** secret steps\n";
    static final String BODY = "{\"path\":\"changes/demo/specs/account/spec.md\",\"requirement\":\"Profile\",\"decision\":\"APPROVED\"}";

    private ReviewApiTestClient reviews() {
        return new ReviewApiTestClient(mockMvc, this::token);
    }

    private String connected(final String owner) throws Exception {
        GitHubITestFixture.stubRepository();
        when(tokens.token("test-app", 123)).thenReturn("integration-token");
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
    @DisplayName("recordRequirementDecision keeps verified approvals of an archived PR change")
    class ArchivedApprovals {
        static final String REVIEWS = "/repos/acme/specs/pulls/1/reviews";
        static final String DEMO = "openspec/changes/demo/specs/account/spec.md";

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

        /** Opens PR 1 with {@code files} as its head, imports it and accepts reviews on it; returns the head SHA. */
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
    }
}
