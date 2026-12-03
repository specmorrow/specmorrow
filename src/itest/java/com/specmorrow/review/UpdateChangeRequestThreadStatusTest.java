package com.specmorrow.review;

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
import static com.specmorrow.review.CommentITestFixture.status;
import static com.specmorrow.review.MentionITestFixture.mention;
import static com.specmorrow.review.MentionITestFixture.stubPerson;
import static com.specmorrow.review.MentionITestFixture.withMentions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("UpdateChangeRequestThreadStatus")
class UpdateChangeRequestThreadStatusTest extends BaseIntegrationTest {
    private static final String SHA = ReviewITestFixture.SHA;

    @MockitoBean
    private GitHubInstallationTokenService tokens;

    @Nested
    @DisplayName("updateChangeRequestThreadStatus")
    class UpdateStatus {
        @Test
        @DisplayName("Should let another member mark an open thread addressed with a note kept as a message")
        void marksAddressed() throws Exception {
            // Arrange
            final String owner = subject();
            final String member = subject();
            final String ref = connectedProject(owner, member);
            final String thread = requestChange(ref, owner);
            // Act
            final ResultActions response = comments().updateChangeRequestThreadStatus(ref, SHA, member, thread, status("ADDRESSED", "Applied the wording"), null, null);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ADDRESSED"))
                    .andExpect(jsonPath("$.messages[1].kind").value("STATUS")).andExpect(jsonPath("$.messages[1].status").value("ADDRESSED"))
                    .andExpect(jsonPath("$.messages[1].body").value("Applied the wording")).andExpect(jsonPath("$.messages[1].author.subject").value(member));
        }

        @Test
        @DisplayName("Should let the requester resolve and reopen a thread")
        void requesterResolvesAndReopens() throws Exception {
            // Arrange
            final String owner = subject();
            final String member = subject();
            final String ref = connectedProject(owner, member);
            final String thread = requestChange(ref, owner);
            comments().updateChangeRequestThreadStatus(ref, SHA, member, thread, status("ADDRESSED"), null, null).andExpect(status().isOk());
            // Act
            final ResultActions resolved = comments().updateChangeRequestThreadStatus(ref, SHA, owner, thread, status("RESOLVED"), null, null);
            // Assert
            resolved.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RESOLVED"));
            comments().updateChangeRequestThreadStatus(ref, SHA, owner, thread, status("OPEN"), null, null)
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("OPEN")).andExpect(jsonPath("$.messages.length()").value(4));
        }

        @Test
        @DisplayName("Should refuse resolving or reopening by anyone but the requester and transitions the status does not allow")
        void refusesInvalidChanges() throws Exception {
            // Arrange
            final String owner = subject();
            final String member = subject();
            final String ref = connectedProject(owner, member);
            final String thread = requestChange(ref, owner);
            final CommentApiTestClient comments = comments();
            // Act / Assert
            comments.updateChangeRequestThreadStatus(ref, SHA, member, thread, status("RESOLVED"), null, null).andExpect(status().isForbidden());
            comments.updateChangeRequestThreadStatus(ref, SHA, owner, thread, status("OPEN"), null, null).andExpect(status().isConflict());
            comments.updateChangeRequestThreadStatus(ref, SHA, owner, thread, status("RESOLVED"), null, null).andExpect(status().isOk());
            comments.updateChangeRequestThreadStatus(ref, SHA, member, thread, status("ADDRESSED"), null, null).andExpect(status().isConflict());
            comments.updateChangeRequestThreadStatus(ref, SHA, member, thread, status("OPEN"), null, null).andExpect(status().isForbidden());
            comments.updateChangeRequestThreadStatusAs(ref, SHA, token(subject(), true), thread, status("ADDRESSED")).andExpect(status().isForbidden());
            comments.updateChangeRequestThreadStatus(ref, SHA, subject(), thread, status("ADDRESSED"), null, null).andExpect(status().isNotFound());
            comments.updateChangeRequestThreadStatus(ref, SHA, owner, thread, "{\"status\":\"CLOSED\"}", null, null).andExpect(status().isBadRequest());
            comments.listChangeRequestThreads(ref, SHA, owner, CHANGE).andExpect(jsonPath("$[0].status").value("RESOLVED"));
        }

        @Test
        @DisplayName("Should save mentions in a status note and keep the requester-only rule for mention-bearing notes")
        void mentionsInStatusNote() throws Exception {
            // Arrange
            final String owner = subject();
            final String member = subject();
            final String ref = connectedProject(owner, member);
            stubPerson(member, "ada", true);
            stubPerson(owner, "otto", true);
            final String thread = requestChange(ref, owner);
            // Act
            final ResultActions addressed = comments().updateChangeRequestThreadStatus(ref, SHA, member, thread,
                    withMentions(CommentITestFixture.status("ADDRESSED", "Done @otto"), mention(owner, 5, 10)), null, null);
            // Assert
            addressed.andExpect(status().isOk()).andExpect(jsonPath("$.messages[1].mentions[0].subject").value(owner));
            comments().updateChangeRequestThreadStatus(ref, SHA, member, thread,
                    withMentions(CommentITestFixture.status("RESOLVED", "Done @otto"), mention(owner, 5, 10)), null, null).andExpect(status().isForbidden());
            comments().updateChangeRequestThreadStatus(ref, SHA, owner, thread,
                    withMentions(CommentITestFixture.status("RESOLVED"), mention(member, 0, 4)), null, null).andExpect(status().isBadRequest());
            // The owner raised the request, so their own request is listed after the newer mention (SP-RV-0054).
            reviews().listMyReviewMentions(owner, false, null, null).andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[0].reason").value("MENTION")).andExpect(jsonPath("$[0].threadStatus").value("ADDRESSED"))
                    .andExpect(jsonPath("$[1].reason").value("OWN_REQUEST"));
        }

        @Test
        @DisplayName("Should let both the requester and the member who entered the request resolve or reopen it, and nobody else")
        void enteredByResolves() throws Exception {
            // Arrange
            final String owner = subject();
            final String grace = subject();
            final String ref = connectedProject(owner, grace);
            final String other = subject();
            projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(other), true).andExpect(status().isOk());
            stubPerson(grace, "grace", true);
            reviews().recordRequirementDecision(ref, SHA, owner,
                    CommentITestFixture.withRequester(ReviewITestFixture.decision("First", "CHANGES_REQUESTED"), grace)).andExpect(status().isOk());
            final String thread = CommentITestFixture.firstRef(comments().listChangeRequestThreads(ref, SHA, owner, CHANGE));
            // Act / Assert
            comments().updateChangeRequestThreadStatus(ref, SHA, other, thread, status("RESOLVED"), null, null).andExpect(status().isForbidden());
            comments().updateChangeRequestThreadStatus(ref, SHA, owner, thread, status("RESOLVED"), null, null)
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RESOLVED"));
            comments().updateChangeRequestThreadStatus(ref, SHA, grace, thread, status("OPEN"), null, null)
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("OPEN"));
        }
    }

    private String requestChange(final String ref, final String owner) throws Exception {
        reviews().recordRequirementDecision(ref, SHA, owner, CommentITestFixture.changeRequest("First", null, null)).andExpect(status().isOk());
        return CommentITestFixture.firstRef(comments().listChangeRequestThreads(ref, SHA, owner, CHANGE));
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
        projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(member), true).andExpect(status().isOk());
        return ref;
    }
}
