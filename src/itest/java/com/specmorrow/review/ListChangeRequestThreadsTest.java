package com.specmorrow.review;

import com.jayway.jsonpath.JsonPath;
import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.CommentApiTestClient;
import com.specmorrow.ReviewApiTestClient;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.openspec.GitHubITestFixture;
import com.specmorrow.openspec.PullRequestITestFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.specmorrow.review.CommentITestFixture.CHANGE;
import static com.specmorrow.review.CommentITestFixture.QUOTE;
import static com.specmorrow.review.CommentITestFixture.SUGGESTION;
import static com.specmorrow.review.CommentITestFixture.changeRequest;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("ListChangeRequestThreads")
class ListChangeRequestThreadsTest extends BaseIntegrationTest {
    private static final String SHA = ReviewITestFixture.SHA;

    @MockitoBean
    private GitHubInstallationTokenService tokens;

    @Nested
    @DisplayName("change request numbers (SP-C-0018, SP-C-0021)")
    class Numbers {
        @Test
        @DisplayName("Should give each change request the next number of its project and list no proposals when none were made")
        void numbersInOrder() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            reviews().recordRequirementDecision(ref, SHA, owner, changeRequest("First", null, null)).andExpect(status().isOk());
            reviews().recordRequirementDecision(ref, SHA, owner, changeRequest("Second", null, null)).andExpect(status().isOk());

            // Act
            final ResultActions response = comments().listChangeRequestThreads(ref, SHA, owner, CHANGE);

            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$[0].number").value("CR-0002")).andExpect(jsonPath("$[1].number").value("CR-0001"))
                    .andExpect(jsonPath("$[0].proposals.length()").value(0)).andExpect(jsonPath("$[0].ref").isString());
        }

        @Test
        @DisplayName("Should start every project at CR-0001")
        void numbersPerProject() throws Exception {
            // Arrange
            final String firstOwner = subject();
            final String secondOwner = subject();
            final String first = connectedProject(firstOwner);
            final String second = connectedProject(secondOwner);
            reviews().recordRequirementDecision(first, SHA, firstOwner, changeRequest("First", null, null)).andExpect(status().isOk());
            reviews().recordRequirementDecision(second, SHA, secondOwner, changeRequest("First", null, null)).andExpect(status().isOk());

            // Act / Assert
            comments().listChangeRequestThreads(first, SHA, firstOwner, CHANGE).andExpect(jsonPath("$[0].number").value("CR-0001"));
            comments().listChangeRequestThreads(second, SHA, secondOwner, CHANGE).andExpect(jsonPath("$[0].number").value("CR-0001"));
        }

        @Test
        @DisplayName("Should return no number for a discussion and not count it")
        void discussionHasNoNumber() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            comments().startDiscussionThread(ref, SHA, owner, CommentITestFixture.discussion("First", "Thoughts?"), null, null).andExpect(status().isOk());
            reviews().recordRequirementDecision(ref, SHA, owner, changeRequest("First", null, null)).andExpect(status().isOk());

            // Act
            final ResultActions response = comments().listChangeRequestThreads(ref, SHA, owner, CHANGE);

            // Assert
            response.andExpect(jsonPath("$[?(@.kind=='DISCUSSION')].number").isEmpty())
                    .andExpect(jsonPath("$[?(@.kind=='CHANGE_REQUEST')].number").value("CR-0001"));
        }
    }

    @Nested
    @DisplayName("listChangeRequestThreads")
    class ListThreads {
        @Test
        @DisplayName("Should return an open thread with quote, suggestion and the reason as opening message when a change is requested")
        void opensThreadOnChangeRequest() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            reviews().recordRequirementDecision(ref, SHA, owner, changeRequest("First", QUOTE, SUGGESTION)).andExpect(status().isOk());
            // Act
            final ResultActions response = comments().listChangeRequestThreads(ref, SHA, owner, CHANGE);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].ref").isString()).andExpect(jsonPath("$[0].id").doesNotExist())
                    .andExpect(jsonPath("$[0].path").value(ReviewITestFixture.PATH)).andExpect(jsonPath("$[0].requirement").value("First"))
                    .andExpect(jsonPath("$[0].status").value("OPEN")).andExpect(jsonPath("$[0].outdated").value(false))
                    .andExpect(jsonPath("$[0].quote").value(QUOTE)).andExpect(jsonPath("$[0].suggestion").value(SUGGESTION))
                    .andExpect(jsonPath("$[0].requestedText").value("### Requirement: First\nThe system SHALL work.\n#### Scenario: Works"))
                    .andExpect(jsonPath("$[0].requestedBy.subject").value(owner)).andExpect(jsonPath("$[0].requestedAt").isString())
                    .andExpect(jsonPath("$[0].messages.length()").value(1)).andExpect(jsonPath("$[0].messages[0].kind").value("REQUEST"))
                    .andExpect(jsonPath("$[0].messages[0].body").value(ReviewITestFixture.REASON))
                    .andExpect(jsonPath("$[0].messages[0].author.subject").value(owner));
            final String history = reviews().listChangeDecisionHistory(ref, SHA, owner, CHANGE).andReturn().getResponse().getContentAsString();
            response.andExpect(jsonPath("$[0].requestedAt").value((String) JsonPath.read(history, "$[0].decidedAt")));
        }

        @Test
        @DisplayName("Should open no thread for approvals and one thread per repeated change request, most recent first")
        void opensOneThreadPerRequest() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            final ReviewApiTestClient reviews = reviews();
            reviews.recordRequirementDecision(ref, SHA, owner, ReviewITestFixture.decision("Second", "APPROVED")).andExpect(status().isOk());
            reviews.recordRequirementDecision(ref, SHA, owner, changeRequest("First", null, null)).andExpect(status().isOk());
            reviews.recordRequirementDecision(ref, SHA, owner, ReviewITestFixture.decision("First", "CHANGES_REQUESTED", "Second thoughts")).andExpect(status().isOk());
            // Act
            final ResultActions response = comments().listChangeRequestThreads(ref, SHA, owner, CHANGE);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[0].messages[0].body").value("Second thoughts"))
                    .andExpect(jsonPath("$[1].messages[0].body").value(ReviewITestFixture.REASON))
                    .andExpect(jsonPath("$[0].quote").doesNotExist());
        }

        @Test
        @DisplayName("Should mark a thread outdated and keep its status when the requirement content changes")
        void marksOutdated() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            reviews().recordRequirementDecision(ref, SHA, owner, changeRequest("First", null, null)).andExpect(status().isOk());
            final String sha = ReviewITestFixture.stubRepository(ReviewITestFixture.DELTA.replace("SHALL work", "SHALL change"));
            openSpecs().syncOpenSpecSnapshot(ref, owner, null).andExpect(status().isOk());
            // Act
            final ResultActions response = comments().listChangeRequestThreads(ref, sha, owner, CHANGE);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$[0].outdated").value(true)).andExpect(jsonPath("$[0].status").value("OPEN"))
                    .andExpect(jsonPath("$[0].contentVersion").value(1));
            comments().listChangeRequestThreads(ref, SHA, owner, CHANGE).andExpect(jsonPath("$[0].outdated").value(false));
        }

        @Test
        @DisplayName("Should return only the requested PR source's threads")
        void isolatesPullRequestThreads() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            final String head = PullRequestITestFixture.delta("## ADDED Requirements\n### Requirement: Profile\nThe system SHALL save.\n");
            PullRequestITestFixture.open(1, false);
            PullRequestITestFixture.open(2, false);
            stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls")).willReturn(okJson("["
                    + PullRequestITestFixture.metadata(1, false, "open", false) + "," + PullRequestITestFixture.metadata(2, false, "open", false) + "]")));
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());
            reviews().recordPullRequestDecision(ref, head, owner, 1,
                    "{\"path\":\"changes/demo/specs/account/spec.md\",\"requirement\":\"Profile\",\"decision\":\"CHANGES_REQUESTED\",\"reason\":\"Too vague\"}")
                    .andExpect(status().isOk());
            // Act
            final ResultActions first = comments().listChangeRequestThreads(ref, head, owner, CHANGE, 1L);
            // Assert
            first.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
            comments().listChangeRequestThreads(ref, head, owner, CHANGE, 2L).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
            final String thread = CommentITestFixture.firstRef(first);
            comments().replyToChangeRequestThread(ref, head, owner, thread, CommentITestFixture.reply("Hi"), null, 2L).andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Should hide the threads of unknown, archived and inaccessible scopes")
        void deniesUnknownScope() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            final CommentApiTestClient comments = comments();
            // Act / Assert
            comments.listChangeRequestThreads(ref, SHA, owner, "changes/unknown").andExpect(status().isNotFound());
            comments.listChangeRequestThreads(ref, SHA, owner, "changes/archive/old").andExpect(status().isNotFound());
            comments.listChangeRequestThreads(ref, "c".repeat(40), owner, CHANGE).andExpect(status().isNotFound());
            comments.listChangeRequestThreads(ref, SHA, subject(), CHANGE).andExpect(status().isNotFound());
            comments.listChangeRequestThreads(ref, SHA, null, CHANGE).andExpect(status().isUnauthorized());
            comments.listChangeRequestThreads(ref, SHA, owner, null).andExpect(status().isBadRequest());
        }
    }

    @Nested
    @DisplayName("recordRequirementDecision with a quote")
    class Quote {
        @Test
        @DisplayName("Should accept a quote that differs from the source only in Markdown emphasis and spacing, or that names a scenario")
        void acceptsRenderedQuote() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            // Act
            final ResultActions response = reviews().recordRequirementDecision(ref, SHA, owner, changeRequest("Second", "system  SHALL also", null));
            // Assert
            response.andExpect(status().isOk());
            reviews().recordRequirementDecision(ref, SHA, owner, changeRequest("First", "Scenario: Works", null)).andExpect(status().isOk());
        }

        @Test
        @DisplayName("Should accept a quote selected across a heading, as the rendered text shows it without the Markdown marker")
        void acceptsQuoteAcrossHeading() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            // Act
            final ResultActions response = reviews().recordRequirementDecision(ref, SHA, owner, changeRequest("First", "The system SHALL work. Scenario: Works", null));
            // Assert
            response.andExpect(status().isOk());
        }

        @Test
        @DisplayName("Should reject a quote missing from the requirement or attached to an approval without recording anything")
        void rejectsMisplacedQuote() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            // Act
            final ResultActions missing = reviews().recordRequirementDecision(ref, SHA, owner, changeRequest("First", "Not in the text", null));
            // Assert
            missing.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0]").value("The quote does not appear in the requirement text"));
            reviews().recordRequirementDecision(ref, SHA, owner,
                    ReviewITestFixture.decision("First", "APPROVED").replace("}", ",\"quote\":\"" + QUOTE + "\"}")).andExpect(status().isBadRequest());
            reviews().recordRequirementDecision(ref, SHA, owner,
                    ReviewITestFixture.decision("First", "REJECTED").replace("}", ",\"suggestion\":\"x\"}")).andExpect(status().isBadRequest());
            comments().listChangeRequestThreads(ref, SHA, owner, CHANGE).andExpect(jsonPath("$.length()").value(0));
            reviews().listChangeDecisionHistory(ref, SHA, owner, CHANGE).andExpect(jsonPath("$.length()").value(0));
        }
    }

    private ReviewApiTestClient reviews() {
        return new ReviewApiTestClient(mockMvc, this::token);
    }

    private CommentApiTestClient comments() {
        return new CommentApiTestClient(mockMvc, this::token);
    }

    private String connectedProject(final String owner) throws Exception {
        ReviewITestFixture.stubRepository(ReviewITestFixture.DELTA);
        when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
        final String ref = projects().createOwnedProject(owner);
        projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null).andExpect(status().isOk());
        return ref;
    }
}
