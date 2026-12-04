package com.specmorrow.review;

import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.ReviewApiTestClient;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.openspec.GitHubITestFixture;
import com.specmorrow.openspec.PullRequestITestFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("GetPullRequestApproval")
class GetPullRequestApprovalTest extends BaseIntegrationTest {
    static final String REVIEWS = "/repos/acme/specs/pulls/1/reviews";
    static final String DEMO = "openspec/changes/demo/specs/account/spec.md";
    @MockitoBean GitHubInstallationTokenService tokens;
    @Autowired JdbcTemplate jdbc;

    private ReviewApiTestClient reviews() {
        return new ReviewApiTestClient(mockMvc, this::token);
    }

    @Nested
    @DisplayName("getPullRequestApproval")
    class GetApproval {
        @Test
        @DisplayName("Should return SUBMITTED once GitHub accepted the approval of the saved head")
        void submitted() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            final String head = openPr(ref, owner, Map.of(DEMO, delta()));
            approve(ref, head, owner);
            // Act
            final ResultActions response = reviews().getPullRequestApproval(ref, head, owner, 1);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUBMITTED"));
        }

        @Test
        @DisplayName("Should return REFUSED when GitHub refused the approval")
        void refused() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            final String head = openPr(ref, owner, Map.of(DEMO, delta()));
            stubFor(post(urlPathEqualTo(REVIEWS)).willReturn(aResponse().withStatus(403)));
            approve(ref, head, owner);
            // Act
            final ResultActions response = reviews().getPullRequestApproval(ref, head, owner, 1);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REFUSED"));
        }

        @Test
        @DisplayName("Should return SKIPPED when the PR was closed on GitHub before the approval was sent")
        void skipped() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            final String head = openPr(ref, owner, Map.of(DEMO, delta()));
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls/1")).willReturn(okJson(
                    PullRequestITestFixture.metadata(1, false, "open", false).replace("\"state\":\"open\"", "\"state\":\"closed\""))));
            approve(ref, head, owner);
            // Act
            final ResultActions response = reviews().getPullRequestApproval(ref, head, owner, 1);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SKIPPED"));
        }

        @Test
        @DisplayName("Should return NONE for a new head commit without an approval attempt")
        void noneForNewHead() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            final String head = openPr(ref, owner, Map.of(DEMO, delta()));
            approve(ref, head, owner);
            final String next = PullRequestITestFixture.commit(Map.of(DEMO, delta()));
            final String moved = PullRequestITestFixture.metadata(1, false, "open", false);
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls")).willReturn(okJson("[" + moved + "]")));
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls/1")).willReturn(okJson(moved)));
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());
            // Act
            final ResultActions response = reviews().getPullRequestApproval(ref, next, owner, 1);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("NONE"));
            reviews().getPullRequestApproval(ref, head, owner, 1).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUBMITTED"));
        }

        @Test
        @DisplayName("Should keep SUBMITTED after a later change request on the PR")
        void keepsSubmittedAfterWithdrawal() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            final String head = openPr(ref, owner, Map.of(DEMO, delta()));
            approve(ref, head, owner);
            reviews().recordPullRequestDecision(ref, head, owner, 1, decision("CHANGES_REQUESTED")).andExpect(status().isOk());
            // Act
            final ResultActions response = reviews().getPullRequestApproval(ref, head, owner, 1);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUBMITTED"));
        }

        @Test
        @DisplayName("Should return the same 404 for a non-member, an unknown snapshot and an unknown PR source")
        void hidesUnknownScopes() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connected(owner);
            final String head = openPr(ref, owner, Map.of(DEMO, delta()));
            // Act
            final ResultActions outsider = reviews().getPullRequestApproval(ref, head, subject(), 1);
            // Assert
            outsider.andExpect(status().isNotFound());
            reviews().getPullRequestApproval(ref, "f".repeat(40), owner, 1).andExpect(status().isNotFound());
            reviews().getPullRequestApproval(ref, head, owner, 99).andExpect(status().isNotFound());
        }
    }

    private String connected(final String owner) throws Exception {
        GitHubITestFixture.stubRepository();
        when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
        final String ref = projects().createOwnedProject(owner);
        projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null).andExpect(status().isOk());
        return ref;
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

    /** Approves the PR's only requirement and waits for the GitHub approval listener to finish. */
    private void approve(final String ref, final String head, final String owner) throws Exception {
        reviews().recordPullRequestDecision(ref, head, owner, 1, decision("APPROVED")).andExpect(status().isOk());
        await(() -> jdbc.queryForObject("select count(*) from event_publication where completion_date is null", Integer.class) == 0);
    }

    /** A delta adding requirement Profile; the random text keeps head SHAs, and so approval claims, unique per run. */
    private static String delta() {
        return "## ADDED Requirements\n### Requirement: Profile\nThe system SHALL keep " + UUID.randomUUID() + ".\n";
    }

    private static String decision(final String decision) {
        return "{\"path\":\"changes/demo/specs/account/spec.md\",\"requirement\":\"Profile\",\"decision\":\"" + decision + "\",\"reason\":\"Needs work\"}";
    }

    private static void await(final BooleanSupplier done) throws InterruptedException {
        for (int attempt = 0; attempt < 100 && !done.getAsBoolean(); attempt++) {
            Thread.sleep(100);
        }
        assertThat(done.getAsBoolean()).isTrue();
    }
}
