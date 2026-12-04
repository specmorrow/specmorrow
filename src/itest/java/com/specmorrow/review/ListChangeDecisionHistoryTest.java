package com.specmorrow.review;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.ReviewApiTestClient;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.openspec.GitHubITestFixture;
import com.specmorrow.project.ProjectITestFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("ListChangeDecisionHistory")
class ListChangeDecisionHistoryTest extends BaseIntegrationTest {
    private static final String CHANGE = "changes/demo";

    @MockitoBean
    private GitHubInstallationTokenService tokens;

    @Nested
    @DisplayName("listChangeDecisionHistory")
    class ListHistory {
        @Test
        @DisplayName("Should return every decision newest first with its previous outcome, member and time")
        void returnsFullHistory() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            final String member = subject();
            projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(member), true).andExpect(status().isOk());
            DecisionImportITestFixture.stubAccount(member, "Ada", "Lovelace");
            final ReviewApiTestClient reviews = reviews();
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("First", "REJECTED")).andExpect(status().isOk());
            reviews.recordRequirementDecisionAs(ref, ReviewITestFixture.SHA, jwt().jwt(token -> token.subject(member).claim("name", "Token Name")),
                    ReviewITestFixture.decision("First", "APPROVED")).andExpect(status().isOk());
            // Act
            final ResultActions response = reviews.listChangeDecisionHistory(ref, ReviewITestFixture.SHA, owner, CHANGE);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[0].path").value(ReviewITestFixture.PATH)).andExpect(jsonPath("$[0].requirement").value("First"))
                    .andExpect(jsonPath("$[0].decision").value("APPROVED")).andExpect(jsonPath("$[0].previousDecision").value("REJECTED"))
                    .andExpect(jsonPath("$[0].decidedBy.subject").value(member)).andExpect(jsonPath("$[0].decidedBy.displayName").value("Ada Lovelace"))
                    .andExpect(jsonPath("$[0].decidedAt").isString()).andExpect(jsonPath("$[0].current").value(true))
                    .andExpect(jsonPath("$[0].contentHash").doesNotExist()).andExpect(jsonPath("$[0].id").doesNotExist())
                    .andExpect(jsonPath("$[1].decision").value("REJECTED")).andExpect(jsonPath("$[1].previousDecision").doesNotExist())
                    .andExpect(jsonPath("$[1].decidedBy.subject").value(owner)).andExpect(jsonPath("$[1].decidedBy.displayName").value(owner));
        }

        @Test
        @DisplayName("Should keep earlier decisions marked as not current when the requirement content changes")
        void retainsEarlierContent() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            final ReviewApiTestClient reviews = reviews();
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("First", "APPROVED")).andExpect(status().isOk());
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("Second", "APPROVED")).andExpect(status().isOk());
            final String sha = ReviewITestFixture.stubRepository(ReviewITestFixture.DELTA.replace("SHALL work", "SHALL change"));
            openSpecs().syncOpenSpecSnapshot(ref, owner, null).andExpect(status().isOk());
            // Act
            final ResultActions response = reviews.listChangeDecisionHistory(ref, sha, owner, CHANGE);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[0].requirement").value("Second")).andExpect(jsonPath("$[0].current").value(true))
                    .andExpect(jsonPath("$[1].requirement").value("First")).andExpect(jsonPath("$[1].current").value(false))
                    .andExpect(jsonPath("$[0].contentVersion").value(1)).andExpect(jsonPath("$[1].contentVersion").value(1));
            reviews.listChangeReviews(ref, sha, owner).andExpect(jsonPath("$[0].requirements[?(@.requirement == 'First')].contentVersion").value(2));
        }

        @Test
        @DisplayName("Should return an empty list when a change has no decisions")
        void returnsEmptyHistory() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            // Act
            final ResultActions response = reviews().listChangeDecisionHistory(ref, ReviewITestFixture.SHA, owner, CHANGE);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
            reviews().listChangeDecisionHistory(ref, ReviewITestFixture.SHA, subject(), CHANGE, true)
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        }

        @Test
        @DisplayName("Should hide the history of unknown, archived and inaccessible scopes")
        void deniesUnknownScope() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            final ReviewApiTestClient reviews = reviews();
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("First", "APPROVED")).andExpect(status().isOk());
            // Act / Assert
            reviews.listChangeDecisionHistory(ref, ReviewITestFixture.SHA, owner, "changes/unknown").andExpect(status().isNotFound());
            reviews.listChangeDecisionHistory(ref, ReviewITestFixture.SHA, owner, "changes/archive/old").andExpect(status().isNotFound());
            reviews.listChangeDecisionHistory(ref, "c".repeat(40), owner, CHANGE).andExpect(status().isNotFound());
            reviews.listChangeDecisionHistory(ref, ReviewITestFixture.SHA, subject(), CHANGE).andExpect(status().isNotFound());
            reviews.listChangeDecisionHistory(ref, ReviewITestFixture.SHA, null, CHANGE).andExpect(status().isUnauthorized());
            reviews.listChangeDecisionHistory(ref, ReviewITestFixture.SHA, owner, null).andExpect(status().isBadRequest());
        }
    }

    private ReviewApiTestClient reviews() {
        return new ReviewApiTestClient(mockMvc, this::token);
    }

    private String connectedProject(final String owner) throws Exception {
        ReviewITestFixture.stubRepository(ReviewITestFixture.DELTA);
        when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
        final String ref = projects().createOwnedProject(owner);
        projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null).andExpect(status().isOk());
        return ref;
    }
}
