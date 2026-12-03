package com.specmorrow.review;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.ReviewApiTestClient;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.openspec.GitHubITestFixture;
import com.specmorrow.openspec.PullRequestITestFixture;
import com.specmorrow.openspec.service.SpecFileHistory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;

import static com.specmorrow.review.DecisionImportITestFixture.record;
import static com.specmorrow.review.DecisionImportITestFixture.request;
import static com.specmorrow.review.ListBaselineReviewsTest.BASELINE;
import static com.specmorrow.review.ListBaselineReviewsTest.SPEC;
import static com.specmorrow.review.ListBaselineReviewsTest.decision;
import static com.specmorrow.review.ListBaselineReviewsTest.files;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("ListRequirementVersions")
class ListRequirementVersionsTest extends BaseIntegrationTest {
    private static final String PR_PATH = "changes/demo/specs/account/spec.md";

    @MockitoBean
    private GitHubInstallationTokenService tokens;

    @MockitoSpyBean
    private SpecFileHistory history;

    @Nested
    @DisplayName("listRequirementVersions")
    class ListVersions {
        @Test
        @DisplayName("Should list versions newest first with their text from the snapshot, a thread and an older saved snapshot")
        void listsVersionsWithText() throws Exception {
            // Arrange
            final String owner = subject();
            final String first = GitHubITestFixture.stubRepository(files(SPEC));
            final String ref = connectedProject(owner);
            reviews().recordRequirementDecision(ref, first, owner, decision("Invoice", "APPROVED", null)).andExpect(status().isOk());
            final String second = sync(ref, owner, SPEC.replace("bill monthly", "bill weekly"));
            reviews().recordRequirementDecision(ref, second, owner, decision("Invoice", "CHANGES_REQUESTED", "Say which day")).andExpect(status().isOk());
            final String third = sync(ref, owner, SPEC.replace("bill monthly", "bill on Mondays"));
            // Act
            final ResultActions response = reviews().listRequirementVersions(ref, third, owner, BASELINE, "Invoice");
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3))
                    .andExpect(jsonPath("$[0].contentVersion").value(3)).andExpect(jsonPath("$[0].current").value(true))
                    .andExpect(jsonPath("$[0].text").value(containsString("bill on Mondays"))).andExpect(jsonPath("$[0].firstRecordedAt").doesNotExist())
                    .andExpect(jsonPath("$[1].contentVersion").value(2)).andExpect(jsonPath("$[1].current").value(false))
                    .andExpect(jsonPath("$[1].text").value(containsString("bill weekly"))).andExpect(jsonPath("$[1].firstRecordedAt").exists())
                    .andExpect(jsonPath("$[2].contentVersion").value(1)).andExpect(jsonPath("$[2].text").value(containsString("bill monthly")));
            reviews().listBaselineReviews(ref, third, owner)
                    .andExpect(jsonPath("$[?(@.changePath == 'specs/billing')].requirements[0].contentVersion").value(3));
        }

        @Test
        @DisplayName("Should name the changes whose added or modified text is a version's text, never a removal, without exposing hashes")
        void namesProducingChanges() throws Exception {
            // Arrange
            final String owner = subject();
            final String first = GitHubITestFixture.stubRepository(files(SPEC));
            final String ref = connectedProject(owner);
            reviews().recordRequirementDecision(ref, first, owner, decision("Invoice", "APPROVED", null)).andExpect(status().isOk());
            final String weekly = "### Requirement: Invoice\nThe system SHALL bill weekly.\n#### Scenario: Bill\n";
            final Map<String, String> next = new HashMap<>(files(SPEC.replace("bill monthly", "bill weekly")));
            next.put("openspec/changes/archive/2026-10-12-weekly/specs/billing/spec.md", "## MODIFIED Requirements\n" + weekly);
            next.put("openspec/changes/archive/2026-10-14-again/specs/billing/spec.md", "## ADDED Requirements\n" + weekly);
            next.put("openspec/changes/drop-invoice/specs/billing/spec.md", "## REMOVED Requirements\n### Requirement: Invoice\n**Reason**: gone\n");
            next.put("openspec/changes/archive/2026-10-13-other/specs/payments/spec.md", "## MODIFIED Requirements\n" + weekly);
            final String second = GitHubITestFixture.remote().commit("refs/heads/main", next);
            GitHubITestFixture.head(second);
            openSpecs().syncOpenSpecSnapshot(ref, owner, null).andExpect(status().isOk());
            // Act
            final ResultActions response = reviews().listRequirementVersions(ref, second, owner, BASELINE, "Invoice");
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[0].changes.length()").value(2))
                    .andExpect(jsonPath("$[0].changes[0].path").value("changes/archive/2026-10-14-again"))
                    .andExpect(jsonPath("$[0].changes[0].operation").value("ADDED"))
                    .andExpect(jsonPath("$[0].changes[1].path").value("changes/archive/2026-10-12-weekly"))
                    .andExpect(jsonPath("$[0].changes[1].name").value("2026-10-12-weekly"))
                    .andExpect(jsonPath("$[0].changes[1].applied").value(true)).andExpect(jsonPath("$[0].changes[1].operation").value("MODIFIED"))
                    .andExpect(jsonPath("$[1].changes.length()").value(0))
                    .andExpect(jsonPath("$[0].contentHash").doesNotExist()).andExpect(jsonPath("$[0].changes[0].contentHash").doesNotExist())
                    .andExpect(jsonPath("$[0].commit.sha").value(second));
        }

        @Test
        @DisplayName("Should return no changes when the current wording differs from every delta section")
        void wordingDiffersFromDelta() throws Exception {
            // Arrange
            final String owner = subject();
            GitHubITestFixture.stubRepository(files(SPEC));
            final String ref = connectedProject(owner);
            final Map<String, String> repository = new HashMap<>(files(SPEC));
            repository.put("openspec/changes/archive/2026-10-12-weekly/specs/billing/spec.md",
                    "## MODIFIED Requirements\n### Requirement: Invoice\nThe system SHALL bill weekly.\n#### Scenario: Bill\n");
            repository.put("openspec/changes/weekly/specs/billing/spec.md", "## ADDED Requirements\n### Requirement: Invoice\nThe system SHALL bill weekly.\n");
            final String sha = GitHubITestFixture.remote().commit("refs/heads/main", repository);
            GitHubITestFixture.head(sha);
            openSpecs().syncOpenSpecSnapshot(ref, owner, null).andExpect(status().isOk());
            // Act
            final ResultActions response = reviews().listRequirementVersions(ref, sha, owner, BASELINE, "Invoice");
            // Assert
            // SP-RV-0035: the archived delta's text is a version of its own, but the current text stays without a change.
            response.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[1].current").value(true)).andExpect(jsonPath("$[1].changes.length()").value(0));
        }

        @Test
        @DisplayName("Should name a change whose delta wraps the version's text differently")
        void matchesRewrappedDelta() throws Exception {
            // Arrange
            final String owner = subject();
            final Map<String, String> repository = new HashMap<>(files(SPEC));
            repository.put("openspec/changes/archive/2026-10-12-monthly/specs/billing/spec.md",
                    "## ADDED Requirements\n### Requirement: Invoice\nThe system SHALL\nbill  monthly.\n#### Scenario: Bill\n");
            final String sha = GitHubITestFixture.stubRepository(repository);
            final String ref = connectedProject(owner);
            // Act
            final ResultActions response = reviews().listRequirementVersions(ref, sha, owner, BASELINE, "Invoice");
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$[0].changes.length()").value(1))
                    .andExpect(jsonPath("$[0].changes[0].path").value("changes/archive/2026-10-12-monthly"));
        }

        @Test
        @DisplayName("Should name the commit that introduced a text no change wrote, skipping later commits that left it unchanged")
        void namesIntroducingCommit() throws Exception {
            // Arrange
            final String owner = subject();
            GitHubITestFixture.stubRepository(files(SPEC));
            final String ref = connectedProject(owner);
            final String weekly = sync(ref, owner, SPEC.replace("bill monthly", "bill weekly"));
            final String later = sync(ref, owner, SPEC.replace("bill monthly", "bill weekly").replace("SHALL refund.", "SHALL refund in full."));
            // Act
            final ResultActions response = reviews().listRequirementVersions(ref, later, owner, BASELINE, "Invoice");
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[0].changes.length()").value(0))
                    .andExpect(jsonPath("$[1].text").value(containsString("bill monthly"))).andExpect(jsonPath("$[1].commit.initial").value(true))
                    .andExpect(jsonPath("$[0].commit.sha").value(weekly)).andExpect(jsonPath("$[0].commit.committedAt").exists())
                    .andExpect(jsonPath("$[0].commit.pullRequest").doesNotExist()).andExpect(jsonPath("$[0].commit.initial").doesNotExist());
        }

        @Test
        @DisplayName("Should name the change a merge brought in with the text, even when archiving reworded its delta, and the merge's pull request")
        void namesChangeOfIntroducingMerge() throws Exception {
            // Arrange
            final String owner = subject();
            final String base = GitHubITestFixture.stubRepository(files(SPEC));
            final String ref = connectedProject(owner);
            final Map<String, String> merged = new HashMap<>(files(SPEC.replace("bill monthly", "bill weekly").replace("SHALL refund.", "SHALL refund in full.")));
            merged.put("openspec/changes/archive/2026-10-12-weekly/specs/billing/spec.md",
                    "## MODIFIED Requirements\n### Requirement: Invoice\nThe system SHALL bill every week.\n#### Scenario: Bill\n");
            merged.put("openspec/changes/archive/2026-10-12-refund/specs/billing/spec.md",
                    "## MODIFIED Requirements\n### Requirement: Refund\nThe system SHALL refund in full.\n");
            final String branch = GitHubITestFixture.remote().commit(List.of(base), merged);
            final String merge = GitHubITestFixture.remote().commit(List.of(base, branch), merged, "Merge pull request #7 from team/weekly");
            GitHubITestFixture.remote().ref("refs/heads/main", merge);
            GitHubITestFixture.head(merge);
            openSpecs().syncOpenSpecSnapshot(ref, owner, null).andExpect(status().isOk());
            // Act
            final ResultActions response = reviews().listRequirementVersions(ref, merge, owner, BASELINE, "Invoice");
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$[0].commit.sha").value(merge)).andExpect(jsonPath("$[0].commit.pullRequest").value(7))
                    .andExpect(jsonPath("$[0].changes.length()").value(1)).andExpect(jsonPath("$[0].changes[0].path").value("changes/archive/2026-10-12-weekly"));
        }

        @Test
        @DisplayName("Should number versions along archived changes without any review activity, with their text and change")
        void numbersArchivedChanges() throws Exception {
            // Arrange
            final String owner = subject();
            GitHubITestFixture.stubRepository(files(SPEC));
            final Map<String, String> weekly = new HashMap<>(files(SPEC.replace("bill monthly", "bill weekly")));
            weekly.put("openspec/changes/archive/2026-10-10-weekly/specs/billing/spec.md", delta("bill weekly"));
            GitHubITestFixture.remote().commit("refs/heads/main", weekly);
            final Map<String, String> mondays = new HashMap<>(weekly);
            mondays.putAll(files(SPEC.replace("bill monthly", "bill on Mondays")));
            mondays.put("openspec/changes/archive/2026-10-12-mondays/specs/billing/spec.md", delta("bill on Mondays"));
            final String head = GitHubITestFixture.remote().commit("refs/heads/main", mondays);
            GitHubITestFixture.head(head);
            final String ref = connectedProject(owner);
            // Act
            final ResultActions response = reviews().listRequirementVersions(ref, head, owner, BASELINE, "Invoice");
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3))
                    .andExpect(jsonPath("$[0].contentVersion").value(3)).andExpect(jsonPath("$[0].current").value(true))
                    .andExpect(jsonPath("$[0].changes[0].path").value("changes/archive/2026-10-12-mondays"))
                    .andExpect(jsonPath("$[1].contentVersion").value(2)).andExpect(jsonPath("$[1].text").value(containsString("bill weekly")))
                    .andExpect(jsonPath("$[1].changes[0].path").value("changes/archive/2026-10-10-weekly"))
                    .andExpect(jsonPath("$[2].contentVersion").value(1)).andExpect(jsonPath("$[2].text").value(containsString("bill monthly")))
                    .andExpect(jsonPath("$[2].changes.length()").value(0)).andExpect(jsonPath("$[2].commit.initial").value(true))
                    .andExpect(jsonPath("$[0].commit.initial").doesNotExist());
            reviews().listBaselineReviews(ref, head, owner)
                    .andExpect(jsonPath("$[?(@.changePath == 'specs/billing')].requirements[0].contentVersion").value(3));
        }

        @Test
        @DisplayName("Should trace a rewrapped text back to the commit that first added the requirement")
        void reflowDoesNotStartVersion() throws Exception {
            // Arrange
            final String owner = subject();
            final String initial = GitHubITestFixture.stubRepository(files(SPEC));
            final String ref = connectedProject(owner);
            final String reflowed = sync(ref, owner, SPEC.replace("SHALL bill monthly.", "SHALL\nbill monthly."));
            // Act
            final ResultActions response = reviews().listRequirementVersions(ref, reflowed, owner, BASELINE, "Invoice");
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].commit.sha").value(initial)).andExpect(jsonPath("$[0].commit.initial").value(true));
        }

        @Test
        @DisplayName("Should return no commit when the Git history is not available")
        void historyNotCached() throws Exception {
            // Arrange
            final String owner = subject();
            final String sha = GitHubITestFixture.stubRepository(files(SPEC));
            final String ref = connectedProject(owner);
            doReturn(new SpecFileHistory.Mainline(List.of(), false)).when(history).mainline(any(), anyLong(), anyString(), anyString());
            // Act
            final ResultActions response = reviews().listRequirementVersions(ref, sha, owner, BASELINE, "Invoice");
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$[0].changes.length()").value(0)).andExpect(jsonPath("$[0].commit").doesNotExist());
        }

        @Test
        @DisplayName("Should return a version without text when its content is in no saved snapshot or thread")
        void earlierTextNotSaved() throws Exception {
            // Arrange
            final String owner = subject();
            final String v1 = "## Requirements\n### Requirement: `SA-B-0001` Invoice\nThe system SHALL bill monthly.\n";
            // The spec started with yearly billing, so the stored initial text is not the imported decision's text.
            GitHubITestFixture.stubRepository(Map.of("openspec/" + BASELINE, v1.replace("bill monthly", "bill yearly")));
            GitHubITestFixture.remote().commit("refs/heads/main", Map.of("openspec/" + BASELINE, v1));
            final String sha = GitHubITestFixture.remote().commit("refs/heads/main", Map.of("openspec/" + BASELINE, v1.replace("bill monthly", "bill weekly")));
            GitHubITestFixture.head(sha);
            final String ref = connectedProject(owner);
            DecisionImportITestFixture.stubAccount(owner, "Ada", "Lovelace");
            reviews().importDecisions(ref, sha, subject(), true, request(List.of(record("SA-B-0001", "approved", "Ada", "2026-09-30T08:00:00Z", null,
                    DecisionImportITestFixture.hash("The system SHALL bill monthly."))), Map.of("Ada", owner), List.of()), null)
                    .andExpect(status().isOk()).andExpect(jsonPath("$.records[0].classification").value("IMPORTED"));
            // Act
            final ResultActions response = reviews().listRequirementVersions(ref, sha, owner, BASELINE, "`SA-B-0001` Invoice");
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3))
                    .andExpect(jsonPath("$[0].current").value(true)).andExpect(jsonPath("$[0].text").value(containsString("bill weekly")))
                    .andExpect(jsonPath("$[1].contentVersion").value(2)).andExpect(jsonPath("$[1].text").doesNotExist())
                    .andExpect(jsonPath("$[2].contentVersion").value(1)).andExpect(jsonPath("$[2].text").value(containsString("bill yearly")));
        }

        @Test
        @DisplayName("Should list a PR requirement's versions with the current text from the PR revision and earlier text from its thread")
        void listsPullRequestVersions() throws Exception {
            // Arrange
            final String owner = subject();
            ReviewITestFixture.stubRepository(ReviewITestFixture.DELTA);
            final String ref = connectedProject(owner);
            final String first = PullRequestITestFixture.delta("## ADDED Requirements\n### Requirement: Profile\nThe system SHALL save.\n");
            PullRequestITestFixture.open(1, false);
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());
            reviews().recordPullRequestDecision(ref, first, owner, 1,
                    "{\"path\":\"" + PR_PATH + "\",\"requirement\":\"Profile\",\"decision\":\"CHANGES_REQUESTED\",\"reason\":\"Say what is saved\"}").andExpect(status().isOk());
            final String second = PullRequestITestFixture.delta("## ADDED Requirements\n### Requirement: Profile\nThe system SHALL save the profile.\n");
            PullRequestITestFixture.open(1, false);
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());
            // Act
            final ResultActions response = reviews().listPullRequestRequirementVersions(ref, second, owner, 1, PR_PATH, "Profile");
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[0].contentVersion").value(2)).andExpect(jsonPath("$[0].current").value(true))
                    .andExpect(jsonPath("$[0].text").value(containsString("save the profile")))
                    .andExpect(jsonPath("$[1].contentVersion").value(1)).andExpect(jsonPath("$[1].text").value(containsString("SHALL save.")))
                    .andExpect(jsonPath("$[0].commit").doesNotExist());
        }

        @Test
        @DisplayName("Should hide versions of an unknown PR source")
        void rejectsUnknownPullRequest() throws Exception {
            // Arrange
            final String owner = subject();
            ReviewITestFixture.stubRepository(ReviewITestFixture.DELTA);
            final String ref = connectedProject(owner);
            final String head = PullRequestITestFixture.delta("## ADDED Requirements\n### Requirement: Profile\nThe system SHALL save.\n");
            PullRequestITestFixture.open(1, false);
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());
            // Act / Assert
            reviews().listPullRequestRequirementVersions(ref, head, owner, 1, PR_PATH, "Profile").andExpect(status().isOk());
            reviews().listPullRequestRequirementVersions(ref, head, owner, 9, PR_PATH, "Profile").andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Should hide versions from non-members, unknown snapshots and unknown headings and require authentication")
        void rejectsUnknownScopes() throws Exception {
            // Arrange
            final String owner = subject();
            final String sha = GitHubITestFixture.stubRepository(files(SPEC));
            final String ref = connectedProject(owner);
            // Act / Assert
            reviews().listRequirementVersions(ref, sha, owner, BASELINE, "Invoice").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
            reviews().listRequirementVersions(ref, sha, subject(), BASELINE, "Invoice").andExpect(status().isNotFound());
            reviews().listRequirementVersions(ref, "0000000", owner, BASELINE, "Invoice").andExpect(status().isNotFound());
            reviews().listRequirementVersions(ref, sha, owner, BASELINE, "Unknown").andExpect(status().isNotFound());
            reviews().listRequirementVersions(ref, sha, null, BASELINE, "Invoice").andExpect(status().isUnauthorized());
        }
    }

    private static String delta(final String text) {
        return "## MODIFIED Requirements\n### Requirement: Invoice\nThe system SHALL " + text + ".\n#### Scenario: Bill\n";
    }

    private String sync(final String ref, final String owner, final String spec) throws Exception {
        final String sha = GitHubITestFixture.remote().commit("refs/heads/main", files(spec));
        GitHubITestFixture.head(sha);
        openSpecs().syncOpenSpecSnapshot(ref, owner, null).andExpect(status().isOk());
        return sha;
    }

    private ReviewApiTestClient reviews() {
        return new ReviewApiTestClient(mockMvc, this::token);
    }

    private String connectedProject(final String owner) throws Exception {
        when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
        final String ref = projects().createOwnedProject(owner);
        projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null).andExpect(status().isOk());
        return ref;
    }
}
