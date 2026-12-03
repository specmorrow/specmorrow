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

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.serverError;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("ListChangeReviews")
class ListChangeReviewsTest extends BaseIntegrationTest {
    @MockitoBean
    private GitHubInstallationTokenService tokens;

    @Nested
    @DisplayName("listChangeReviews")
    class ListReviews {
        @Test
        @DisplayName("Should count active delta anchors as pending when no decisions are saved")
        void countsPendingAnchors() throws Exception {
            // Arrange
            ReviewITestFixture.stubRepository(ReviewITestFixture.DELTA);
            when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null).andExpect(status().isOk());
            final ReviewApiTestClient reviews = new ReviewApiTestClient(mockMvc, ListChangeReviewsTest.this::token);
            // Act
            final ResultActions response = reviews.listChangeReviews(ref, ReviewITestFixture.SHA, owner);
            // Assert
            reviews.listChangeReviews(ref, ReviewITestFixture.SHA, subject(), true).andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1));
            response.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].total").value(2)).andExpect(jsonPath("$[0].pending").value(2))
                    .andExpect(jsonPath("$[0].recorded").value(0)).andExpect(jsonPath("$[0].status").value("NOT_STARTED"))
                    .andExpect(jsonPath("$[0].capabilities[0]").value("project"));
        }

        @Test
        @DisplayName("Should count each requirement heading once and list every capability when a change repeats a heading across delta sections")
        void deduplicatesAnchorsAndListsCapabilities() throws Exception {
            // Arrange
            final String sha = ReviewITestFixture.stubRepositoryWithRepeatedHeadingAndSecondCapability();
            when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null).andExpect(status().isOk());
            final ReviewApiTestClient reviews = new ReviewApiTestClient(mockMvc, ListChangeReviewsTest.this::token);
            // Act
            final ResultActions response = reviews.listChangeReviews(ref, sha, owner);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].changePath").value("changes/demo"))
                    .andExpect(jsonPath("$[0].total").value(3)).andExpect(jsonPath("$[0].pending").value(3))
                    .andExpect(jsonPath("$[0].capabilities", containsInAnyOrder("project", "billing")))
                    .andExpect(jsonPath("$[0].id").doesNotExist())
                    .andExpect(jsonPath("$[0].requirements[*].requirement", containsInAnyOrder("First", "Second", "Invoice")));
        }

        @Test
        @DisplayName("Should attribute the current outcome to the member who recorded the latest decision")
        void attributesLatestDecision() throws Exception {
            // Arrange
            ReviewITestFixture.stubRepository(ReviewITestFixture.DELTA);
            when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null).andExpect(status().isOk());
            final String member = subject();
            projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(member), true).andExpect(status().isOk());
            DecisionImportITestFixture.stubAccount(member, "Ada", "Lovelace");
            final ReviewApiTestClient reviews = new ReviewApiTestClient(mockMvc, ListChangeReviewsTest.this::token);
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("First", "CHANGES_REQUESTED")).andExpect(status().isOk());
            reviews.recordRequirementDecisionAs(ref, ReviewITestFixture.SHA, jwt().jwt(token -> token.subject(member).claim("preferred_username", "ada")),
                    ReviewITestFixture.decision("First", "APPROVED")).andExpect(status().isOk());
            // Act
            final ResultActions response = reviews.listChangeReviews(ref, ReviewITestFixture.SHA, owner);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$[0].requirements[0].decision").value("APPROVED"))
                    .andExpect(jsonPath("$[0].requirements[0].decidedBy.subject").value(member))
                    .andExpect(jsonPath("$[0].requirements[0].decidedBy.displayName").value("Ada Lovelace"))
                    .andExpect(jsonPath("$[0].requirements[0].decidedAt").isString())
                    .andExpect(jsonPath("$[0].requirements[1].decision").value("PENDING"))
                    .andExpect(jsonPath("$[0].requirements[1].decidedBy").doesNotExist())
                    .andExpect(jsonPath("$[0].requirements[1].decidedAt").doesNotExist());
        }

        @Test
        @DisplayName("Should return the current account name after the deciding member is renamed")
        void returnsRenamedMember() throws Exception {
            // Arrange
            ReviewITestFixture.stubRepository(ReviewITestFixture.DELTA);
            when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null).andExpect(status().isOk());
            DecisionImportITestFixture.stubAccount(owner, "Ada", "Lovelace");
            final ReviewApiTestClient reviews = new ReviewApiTestClient(mockMvc, ListChangeReviewsTest.this::token);
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("First", "APPROVED")).andExpect(status().isOk());
            DecisionImportITestFixture.stubAccount(owner, "Ada", "Byron");
            // Act
            final ResultActions response = reviews.listChangeReviews(ref, ReviewITestFixture.SHA, owner);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$[0].requirements[0].decidedBy.displayName").value("Ada Byron"));
        }

        @Test
        @DisplayName("Should return the subject as the name when Keycloak cannot be reached")
        void fallsBackToSubject() throws Exception {
            // Arrange
            ReviewITestFixture.stubRepository(ReviewITestFixture.DELTA);
            when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null).andExpect(status().isOk());
            stubFor(get(urlPathEqualTo("/admin/realms/specmorrow/users/" + owner)).willReturn(serverError()));
            final ReviewApiTestClient reviews = new ReviewApiTestClient(mockMvc, ListChangeReviewsTest.this::token);
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("First", "APPROVED")).andExpect(status().isOk());
            // Act
            final ResultActions response = reviews.listChangeReviews(ref, ReviewITestFixture.SHA, owner);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$[0].requirements[0].decidedBy.subject").value(owner))
                    .andExpect(jsonPath("$[0].requirements[0].decidedBy.displayName").value(owner));
        }

        @Test
        @DisplayName("Should hide summaries when a project or snapshot is inaccessible")
        void deniesUnknownScope() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            final ReviewApiTestClient reviews = new ReviewApiTestClient(mockMvc, ListChangeReviewsTest.this::token);
            // Act / Assert
            reviews.listChangeReviews(ref, ReviewITestFixture.SHA, owner).andExpect(status().isNotFound());
            reviews.listChangeReviews(ref, ReviewITestFixture.SHA, subject()).andExpect(status().isNotFound());
            reviews.listChangeReviews(ref, ReviewITestFixture.SHA, null).andExpect(status().isUnauthorized());
        }
    }

}
