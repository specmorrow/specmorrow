package com.specmorrow.review;

import java.util.Map;
import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.CommentApiTestClient;
import com.specmorrow.ReviewApiTestClient;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.openspec.GitHubITestFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("ListBaselineReviews")
class ListBaselineReviewsTest extends BaseIntegrationTest {
    static final String BASELINE = "specs/billing/spec.md";
    static final String SPEC = "# Billing\n\n## Requirements\n### Requirement: Invoice\nThe system SHALL bill monthly.\n#### Scenario: Bill\n### Requirement: Refund\nThe system SHALL refund.\n";

    @MockitoBean
    private GitHubInstallationTokenService tokens;

    @Nested
    @DisplayName("listBaselineReviews")
    class ListBaseline {
        @Test
        @DisplayName("Should return baseline outcomes per capability and keep them out of the change listing")
        void readsBaselineOutcomes() throws Exception {
            // Arrange
            final String owner = subject();
            final String sha = stubRepository(SPEC);
            final String ref = connectedProject(owner);
            reviews().recordRequirementDecision(ref, sha, owner, decision("Invoice", "APPROVED", null)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.changePath").value("specs/billing")).andExpect(jsonPath("$.approved").value(1));
            // Act
            final ResultActions response = reviews().listBaselineReviews(ref, sha, owner);
            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.changePath == 'specs/billing')].requirements[0].decision").value("APPROVED"))
                    .andExpect(jsonPath("$[?(@.changePath == 'specs/billing')].requirements[0].decidedBy.subject").value(owner))
                    .andExpect(jsonPath("$[?(@.changePath == 'specs/billing')].requirements[1].decision").value("PENDING"));
            reviews().listChangeReviews(ref, sha, owner).andExpect(jsonPath("$[?(@.changePath =~ /specs.*/)]").isEmpty());
        }

        @Test
        @DisplayName("Should make a baseline decision pending when the text changes and keep it as earlier content")
        void textChangeMakesPending() throws Exception {
            // Arrange
            final String owner = subject();
            final String sha = stubRepository(SPEC);
            final String ref = connectedProject(owner);
            reviews().recordRequirementDecision(ref, sha, owner, decision("Invoice", "APPROVED", null)).andExpect(status().isOk());
            final String later = GitHubITestFixture.remote().commit("refs/heads/main", files(SPEC.replace("bill monthly", "bill weekly")));
            GitHubITestFixture.head(later);
            openSpecs().syncOpenSpecSnapshot(ref, owner, null).andExpect(status().isOk());
            // Act
            final ResultActions response = reviews().listBaselineReviews(ref, later, owner);
            // Assert
            response.andExpect(jsonPath("$[?(@.changePath == 'specs/billing')].requirements[0].decision").value("PENDING"))
                    .andExpect(jsonPath("$[?(@.changePath == 'specs/billing')].requirements[0].contentVersion").value(2));
            reviews().listChangeDecisionHistory(ref, later, owner, "specs/billing").andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].current").value(false))
                    .andExpect(jsonPath("$[0].contentVersion").value(1));
        }

        @Test
        @DisplayName("Should open a baseline change-request thread listed under the capability only")
        void baselineThreads() throws Exception {
            // Arrange
            final String owner = subject();
            final String sha = stubRepository(SPEC);
            final String ref = connectedProject(owner);
            // Act
            reviews().recordRequirementDecision(ref, sha, owner, decision("Refund", "CHANGES_REQUESTED", "Name the refund window")).andExpect(status().isOk());
            // Assert
            final CommentApiTestClient comments = new CommentApiTestClient(mockMvc, ListBaselineReviewsTest.this::token);
            comments.listChangeRequestThreads(ref, sha, owner, "specs/billing").andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].path").value(BASELINE))
                    .andExpect(jsonPath("$[0].messages[0].body").value("Name the refund window"));
            comments.listChangeRequestThreads(ref, sha, owner, "changes/demo").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
            reviews().listChangeDecisionHistory(ref, sha, owner, "specs/billing").andExpect(jsonPath("$[0].decision").value("CHANGES_REQUESTED"));
        }

        @Test
        @DisplayName("Should hide baseline reviews from non-members and unknown snapshots and require authentication")
        void rejectsCallers() throws Exception {
            // Arrange
            final String owner = subject();
            final String sha = stubRepository(SPEC);
            final String ref = connectedProject(owner);
            // Act / Assert
            reviews().listBaselineReviews(ref, sha, subject()).andExpect(status().isNotFound());
            reviews().listBaselineReviews(ref, "0000000", owner).andExpect(status().isNotFound());
            reviews().listBaselineReviews(ref, sha, null).andExpect(status().isUnauthorized());
        }
    }

    static String decision(final String requirement, final String outcome, final String reason) {
        return "{\"path\":\"" + BASELINE + "\",\"requirement\":\"" + requirement + "\",\"decision\":\"" + outcome + "\""
                + (reason == null ? "" : ",\"reason\":\"" + reason + "\"") + "}";
    }

    static Map<String, String> files(final String spec) {
        return Map.of("openspec/" + BASELINE, spec, "openspec/" + ReviewITestFixture.PATH, ReviewITestFixture.DELTA);
    }

    private static String stubRepository(final String spec) {
        return GitHubITestFixture.stubRepository(files(spec));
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
