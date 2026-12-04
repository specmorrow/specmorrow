package com.specmorrow.review;

import com.jayway.jsonpath.JsonPath;
import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.CommentApiTestClient;
import com.specmorrow.ReviewApiTestClient;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.openspec.GitHubITestFixture;
import com.specmorrow.project.ProjectITestFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

import static com.specmorrow.review.CommentITestFixture.CHANGE;
import static com.specmorrow.review.CommentITestFixture.discussion;
import static com.specmorrow.review.MentionITestFixture.mention;
import static com.specmorrow.review.MentionITestFixture.stubPerson;
import static com.specmorrow.review.MentionITestFixture.withMentions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("StartDiscussionThread")
class StartDiscussionThreadTest extends BaseIntegrationTest {
    private static final String SHA = ReviewITestFixture.SHA;

    @MockitoBean
    private GitHubInstallationTokenService tokens;

    @Nested
    @DisplayName("startDiscussionThread")
    class Start {
        @Test
        @DisplayName("Should open a discussion with the opening message and record no decision")
        void startsDiscussion() throws Exception {
            // Arrange
            final String owner = subject();
            final String member = subject();
            final String ref = connectedProject(owner, member);
            // Act
            final ResultActions response = comments().startDiscussionThread(ref, SHA, member, discussion("First", "  Does this cover refunds?  "), "start-" + member, null);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.kind").value("DISCUSSION")).andExpect(jsonPath("$.status").value("OPEN"))
                    .andExpect(jsonPath("$.requestedBy.subject").value(member)).andExpect(jsonPath("$.quote").doesNotExist())
                    .andExpect(jsonPath("$.messages[0].kind").value("REQUEST")).andExpect(jsonPath("$.messages[0].body").value("Does this cover refunds?"));
            comments().startDiscussionThread(ref, SHA, member, discussion("First", "  Does this cover refunds?  "), "start-" + member, null)
                    .andExpect(status().isOk()).andExpect(jsonPath("$.ref").value(JsonPath.<String>read(response.andReturn().getResponse().getContentAsString(), "$.ref")));
            comments().listChangeRequestThreads(ref, SHA, owner, CHANGE).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].kind").value("DISCUSSION"));
            reviews().listChangeDecisionHistory(ref, SHA, owner, CHANGE).andExpect(jsonPath("$.length()").value(0));
        }

        @Test
        @DisplayName("Should open a discussion on a baseline requirement with its text and refuse an unknown baseline requirement")
        void startsBaselineDiscussion() throws Exception {
            // Arrange
            final String owner = subject();
            final String member = subject();
            final String ref = connectedProject(owner, member);
            final String body = "{\"path\":\"specs/project/spec.md\",\"requirement\":\"%s\",\"body\":\"Still true?\"}";
            // Act
            final ResultActions response = comments().startDiscussionThread(ref, SHA, member, body.formatted("Imported"), "baseline-" + member, null);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.kind").value("DISCUSSION")).andExpect(jsonPath("$.path").value("specs/project/spec.md"))
                    .andExpect(jsonPath("$.requestedText").value(org.hamcrest.Matchers.containsString("The system SHALL import this spec.")));
            comments().listChangeRequestThreads(ref, SHA, owner, "specs/project").andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].messages[0].body").value("Still true?"));
            comments().startDiscussionThread(ref, SHA, member, body.formatted("Missing"), null, null).andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Should let the starter resolve a discussion and refuse marking it addressed")
        void resolvesDiscussion() throws Exception {
            // Arrange
            final String owner = subject();
            final String member = subject();
            final String ref = connectedProject(owner, member);
            final String thread = JsonPath.read(comments().startDiscussionThread(ref, SHA, owner, discussion("First", "Question"), null, null)
                    .andReturn().getResponse().getContentAsString(), "$.ref");
            // Act / Assert
            comments().updateChangeRequestThreadStatus(ref, SHA, member, thread, CommentITestFixture.status("ADDRESSED"), null, null).andExpect(status().isConflict());
            comments().updateChangeRequestThreadStatus(ref, SHA, owner, thread, CommentITestFixture.status("RESOLVED"), null, null)
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RESOLVED"));
        }

        @Test
        @DisplayName("Should reject blank messages, unknown or archived requirements and non-members")
        void rejectsInvalidStarts() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner, null);
            final CommentApiTestClient comments = comments();
            // Act / Assert
            comments.startDiscussionThread(ref, SHA, owner, discussion("First", "  "), null, null).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0]").value("A discussion needs an opening message"));
            comments.startDiscussionThread(ref, SHA, owner, discussion("Unknown", "Hi"), null, null).andExpect(status().isNotFound());
            comments.startDiscussionThread(ref, SHA, owner, discussion("First", "Hi").replace("changes/demo", "changes/archive/old"), null, null).andExpect(status().isNotFound());
            comments.startDiscussionThread(ref, SHA, subject(), discussion("First", "Hi"), null, null).andExpect(status().isNotFound());
            comments.startDiscussionThread(ref, SHA, null, discussion("First", "Hi"), null, null).andExpect(status().isUnauthorized());
            comments.listChangeRequestThreads(ref, SHA, owner, CHANGE).andExpect(jsonPath("$.length()").value(0));
        }

        @Test
        @DisplayName("Should save mentions in the opening message of a discussion")
        void mentionsInDiscussion() throws Exception {
            // Arrange
            final String owner = subject();
            final String member = subject();
            final String ref = connectedProject(owner, member);
            stubPerson(member, "ada", true);
            // Act
            final ResultActions response = comments().startDiscussionThread(ref, SHA, owner,
                    withMentions(discussion("First", "Ask @ada"), mention(member, 4, 8)), null, null);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.messages[0].mentions[0].subject").value(member))
                    .andExpect(jsonPath("$.messages[0].mentions[0].displayName").value("Name ada"));
            reviews().listMyReviewMentions(member, false, null, null).andExpect(jsonPath("$[0].threadKind").value("DISCUSSION"));
        }
    }

    private ReviewApiTestClient reviews() {
        return new ReviewApiTestClient(mockMvc, this::token);
    }

    private CommentApiTestClient comments() {
        return new CommentApiTestClient(mockMvc, this::token);
    }

    private String connectedProject(final String owner, final String member) throws Exception {
        ReviewITestFixture.stubRepository(ReviewITestFixture.DELTA);
        when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
        final String ref = projects().createOwnedProject(owner);
        projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null).andExpect(status().isOk());
        if (member != null) {
            projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(member), true).andExpect(status().isOk());
        }
        return ref;
    }
}
