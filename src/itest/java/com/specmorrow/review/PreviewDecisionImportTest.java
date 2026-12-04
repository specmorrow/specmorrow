package com.specmorrow.review;

import java.util.List;
import java.util.Map;
import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.ReviewApiTestClient;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.openspec.GitHubITestFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

import static com.specmorrow.review.DecisionImportITestFixture.FIRST_HASH;
import static com.specmorrow.review.DecisionImportITestFixture.record;
import static com.specmorrow.review.DecisionImportITestFixture.request;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("PreviewDecisionImport")
class PreviewDecisionImportTest extends BaseIntegrationTest {
    private static final String AT = "2026-09-30T08:00:00Z";

    @MockitoBean
    private GitHubInstallationTokenService tokens;

    @Nested
    @DisplayName("previewDecisionImport")
    class PreviewImport {
        @Test
        @DisplayName("Should classify every record and list every name without writing anything")
        void classifiesMixedExport() throws Exception {
            // Arrange
            final String owner = subject();
            final String outsider = subject();
            final String admin = subject();
            final String sha = DecisionImportITestFixture.stubRepository();
            final String ref = connectedProject(owner);
            DecisionImportITestFixture.stubAccount(owner, "Ada", "Lovelace");
            DecisionImportITestFixture.stubAccount(outsider, "Grace", "Hopper");
            final ReviewApiTestClient reviews = new ReviewApiTestClient(mockMvc, PreviewDecisionImportTest.this::token);
            final String body = request(List.of(
                    record("SA-T-0001", "approved", "Ada", AT, null, FIRST_HASH),
                    record("SA-T-0002", "decision_pending", "Ada", AT, null, null),
                    record("SA-T-0099", "approved", "Ada", AT, null, null),
                    record("SA-T-0002", "approved", "Nobody", AT, null, null),
                    record("SA-T-0002", "rejected", "Grace", AT, "Too vague", null),
                    record("SA-T-0002", "approved", null, AT, null, null),
                    record("SA-T-0002", "approved", "Ada", "2026-09-30T09:00:00Z", null, "000000000000"),
                    record("SA-T-0002", null, "Ada", AT, null, null)),
                    Map.of("Ada", owner, "Grace", outsider), List.of());
            // Act
            final ResultActions response = reviews.previewDecisionImport(ref, sha, admin, true, body);
            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$.records[0].classification").value("MATCHED"))
                    .andExpect(jsonPath("$.records[0].changePath").value(DecisionImportITestFixture.CHANGE))
                    .andExpect(jsonPath("$.records[0].requirement").value(DecisionImportITestFixture.FIRST))
                    .andExpect(jsonPath("$.records[0].decision").value("APPROVED"))
                    .andExpect(jsonPath("$.records[1].classification").value("SKIPPED_NO_DECISION"))
                    .andExpect(jsonPath("$.records[2].classification").value("NO_ACTIVE_CHANGE"))
                    .andExpect(jsonPath("$.records[3].classification").value("UNMAPPED_REVIEWER"))
                    .andExpect(jsonPath("$.records[3].names[0]").value("Nobody"))
                    .andExpect(jsonPath("$.records[4].classification").value("NOT_A_MEMBER"))
                    .andExpect(jsonPath("$.records[4].names[0]").value("Grace"))
                    .andExpect(jsonPath("$.records[5].classification").value("INVALID"))
                    .andExpect(jsonPath("$.records[6].classification").value("CONTENT_UNVERIFIED"))
                    .andExpect(jsonPath("$.records[7].classification").value("SKIPPED_NO_DECISION"))
                    .andExpect(jsonPath("$.reviewers[?(@.name == 'Ada')].displayName").value("Ada Lovelace"))
                    .andExpect(jsonPath("$.reviewers[?(@.name == 'Nobody')].accountId").isEmpty());
            reviews.listChangeReviews(ref, sha, owner).andExpect(jsonPath("$[0].recorded").value(0));
            reviews.previewDecisionImport(ref, sha, admin, true, request(List.of(record("SA-T-0001", "approved", "Never Mapped", AT, null, FIRST_HASH)), Map.of(), List.of()))
                    .andExpect(jsonPath("$.records[0].classification").value("UNMAPPED_REVIEWER"));
        }

        @Test
        @DisplayName("Should classify a record ALREADY_DECIDED when Specmorrow holds a decision for that content")
        void specmorrowDecisionWins() throws Exception {
            // Arrange
            final String owner = subject();
            final String sha = DecisionImportITestFixture.stubRepository();
            final String ref = connectedProject(owner);
            DecisionImportITestFixture.stubAccount(owner, "Ada", "Lovelace");
            final ReviewApiTestClient reviews = new ReviewApiTestClient(mockMvc, PreviewDecisionImportTest.this::token);
            reviews.recordRequirementDecision(ref, sha, owner, ReviewITestFixture.decision(DecisionImportITestFixture.FIRST, "APPROVED"))
                    .andExpect(status().isOk());
            // Act
            final ResultActions response = reviews.previewDecisionImport(ref, sha, subject(), true,
                    request(List.of(record("SA-T-0001", "rejected", "Ada", AT, "No", FIRST_HASH)), Map.of("Ada", owner), List.of()));
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.records[0].classification").value("ALREADY_DECIDED"));
        }

        @Test
        @DisplayName("Should deny non-administrators, require authentication and reject unknown scopes and invalid bodies")
        void rejectsCallersAndScopes() throws Exception {
            // Arrange
            final String owner = subject();
            final String sha = DecisionImportITestFixture.stubRepository();
            final String ref = connectedProject(owner);
            final ReviewApiTestClient reviews = new ReviewApiTestClient(mockMvc, PreviewDecisionImportTest.this::token);
            final String body = request(List.of(record("SA-T-0001", "approved", "Ada", AT, null, FIRST_HASH)), Map.of(), List.of());
            // Act / Assert
            reviews.previewDecisionImport(ref, sha, owner, false, body).andExpect(status().isForbidden());
            reviews.previewDecisionImport(ref, sha, null, false, body).andExpect(status().isUnauthorized());
            reviews.previewDecisionImport("unknown-project", sha, subject(), true, body).andExpect(status().isNotFound());
            reviews.previewDecisionImport(ref, "0000000", subject(), true, body).andExpect(status().isNotFound());
            reviews.previewDecisionImport(ref, sha, subject(), true, "{\"source\":\"review-artifact\",\"records\":[]}").andExpect(status().isBadRequest());
        }
    }

    private String connectedProject(final String owner) throws Exception {
        when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
        final String ref = projects().createOwnedProject(owner);
        projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null).andExpect(status().isOk());
        return ref;
    }
}
