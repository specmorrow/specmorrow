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
import static com.specmorrow.review.CommentITestFixture.reply;
import static com.specmorrow.review.MentionITestFixture.mention;
import static com.specmorrow.review.MentionITestFixture.stubPerson;
import static com.specmorrow.review.MentionITestFixture.withMentions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("ReplyToChangeRequestThread")
class ReplyToChangeRequestThreadTest extends BaseIntegrationTest {
    private static final String SHA = ReviewITestFixture.SHA;

    @MockitoBean
    private GitHubInstallationTokenService tokens;

    @Nested
    @DisplayName("replyToChangeRequestThread")
    class Reply {
        @Test
        @DisplayName("Should append the reply with its member and time and return the thread")
        void appendsReply() throws Exception {
            // Arrange
            final String owner = subject();
            final String member = subject();
            final String ref = connectedProject(owner, member);
            final String thread = requestChange(ref, owner);
            DecisionImportITestFixture.stubAccount(member, "Grace", "Hopper");
            // Act
            final ResultActions response = comments().replyToChangeRequestThread(ref, SHA, member, thread, reply("  Fixed in the next push  "), null, null);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.ref").value(thread))
                    .andExpect(jsonPath("$.messages.length()").value(2)).andExpect(jsonPath("$.messages[1].kind").value("REPLY"))
                    .andExpect(jsonPath("$.messages[1].body").value("Fixed in the next push"))
                    .andExpect(jsonPath("$.messages[1].author.subject").value(member))
                    .andExpect(jsonPath("$.messages[1].author.displayName").value("Grace Hopper")).andExpect(jsonPath("$.messages[1].createdAt").isString());
        }

        @Test
        @DisplayName("Should replay a retry under the same key and refuse the key for other content")
        void replaysRetry() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner, null);
            final String thread = requestChange(ref, owner);
            final String key = "reply-" + thread;
            comments().replyToChangeRequestThread(ref, SHA, owner, thread, reply("Once"), key, null).andExpect(status().isOk());
            // Act
            final ResultActions retry = comments().replyToChangeRequestThread(ref, SHA, owner, thread, reply("Once"), key, null);
            // Assert
            retry.andExpect(status().isOk()).andExpect(jsonPath("$.messages.length()").value(2));
            comments().replyToChangeRequestThread(ref, SHA, owner, thread, reply("Different"), key, null).andExpect(status().isConflict());
        }

        @Test
        @DisplayName("Should reject blank replies, non-members and unknown threads")
        void rejectsInvalidReplies() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner, null);
            final String thread = requestChange(ref, owner);
            final CommentApiTestClient comments = comments();
            // Act / Assert
            comments.replyToChangeRequestThread(ref, SHA, owner, thread, reply("   "), null, null).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0]").value("A reply cannot be blank"));
            comments.replyToChangeRequestThread(ref, SHA, owner, thread, "{}", null, null).andExpect(status().isBadRequest());
            comments.replyToChangeRequestThread(ref, SHA, owner, thread, reply("x".repeat(2001)), null, null).andExpect(status().isBadRequest());
            comments.replyToChangeRequestThread(ref, SHA, subject(), thread, reply("Hi"), null, null).andExpect(status().isNotFound());
            comments.replyToChangeRequestThread(ref, SHA, owner, "unknown", reply("Hi"), null, null).andExpect(status().isNotFound());
            comments.replyToChangeRequestThread(ref, SHA, null, thread, reply("Hi"), null, null).andExpect(status().isUnauthorized());
            comments.listChangeRequestThreads(ref, SHA, owner, CHANGE).andExpect(jsonPath("$[0].messages.length()").value(1));
        }

        @Test
        @DisplayName("Should save mentions with the reply, return their spans and give each person one inbox entry per message")
        void savesMentions() throws Exception {
            // Arrange
            final String owner = subject();
            final String ada = subject();
            final String bob = subject();
            final String ref = connectedProject(owner, ada);
            projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(bob), true).andExpect(status().isOk());
            stubPerson(ada, "ada", true);
            stubPerson(bob, "bob", true);
            final String thread = requestChange(ref, owner);
            // Act
            final ResultActions response = comments().replyToChangeRequestThread(ref, SHA, owner, thread,
                    withMentions(reply("Hi @ada and @ada, cc @bob"), mention(ada, 3, 7), mention(ada, 12, 16), mention(bob, 21, 25)), null, null);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.messages[1].ref").isString())
                    .andExpect(jsonPath("$.messages[1].mentions.length()").value(3))
                    .andExpect(jsonPath("$.messages[1].mentions[0].subject").value(ada)).andExpect(jsonPath("$.messages[1].mentions[0].username").value("ada"))
                    .andExpect(jsonPath("$.messages[1].mentions[0].start").value(3)).andExpect(jsonPath("$.messages[1].mentions[0].end").value(7))
                    .andExpect(jsonPath("$.messages[1].mentions[2].subject").value(bob));
            reviews().listMyReviewMentions(ada, false, null, null).andExpect(jsonPath("$.length()").value(1));
            reviews().listMyReviewMentions(bob, false, null, null).andExpect(jsonPath("$.length()").value(1));
            comments().replyToChangeRequestThread(ref, SHA, owner, thread, withMentions(reply("Again @ada"), mention(ada, 6, 10)), null, null)
                    .andExpect(status().isOk());
            reviews().listMyReviewMentions(ada, false, null, null).andExpect(jsonPath("$.length()").value(2));
            comments().replyToChangeRequestThread(ref, SHA, owner, thread, reply("Plain @bob"), null, null).andExpect(status().isOk());
            reviews().listMyReviewMentions(bob, false, null, null).andExpect(jsonPath("$.length()").value(1));
        }

        @Test
        @DisplayName("Should refuse invalid or stale mentions without saving the reply or claiming its key")
        void refusesInvalidMentions() throws Exception {
            // Arrange
            final String owner = subject();
            final String ada = subject();
            final String outsider = subject();
            final String disabled = subject();
            final String ref = connectedProject(owner, ada);
            projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(disabled), true).andExpect(status().isOk());
            stubPerson(ada, "ada", true);
            stubPerson(outsider, "otto", true);
            stubPerson(disabled, "dora", false);
            final String thread = requestChange(ref, owner);
            final String key = "mention-" + thread;
            // Act / Assert
            for (final String invalid : new String[] {
                    withMentions(reply("Hi @otto"), mention(outsider, 3, 8)),
                    withMentions(reply("Hi @dora"), mention(disabled, 3, 8)),
                    withMentions(reply("Hi @Ada"), mention(ada, 3, 7)),
                    withMentions(reply("Hi @ada"), mention("subject-unknown", 3, 7)),
            }) {
                comments().replyToChangeRequestThread(ref, SHA, owner, thread, invalid, key, null).andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.errors[0]").value("A mention does not match a member of this project"));
            }
            for (final String invalid : new String[] {
                    withMentions(reply("Hi @ada"), mention(ada, 3, 9)),
                    withMentions(reply("Hi @ada"), mention(ada, 2, 7)),
                    withMentions(reply("Hi @ada @ada"), mention(ada, 3, 7), mention(ada, 5, 12)),
            }) {
                comments().replyToChangeRequestThread(ref, SHA, owner, thread, invalid, key, null).andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.errors[0]").value("A mention does not match its position in the message"));
            }
            comments().listChangeRequestThreads(ref, SHA, owner, CHANGE).andExpect(jsonPath("$[0].messages.length()").value(1));
            comments().replyToChangeRequestThread(ref, SHA, owner, thread, withMentions(reply("Hi @ada"), mention(ada, 3, 7)), key, null)
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Should replay a mention-bearing retry without duplicates even after the recipient leaves, and refuse changed mentions")
        void replaysMentions() throws Exception {
            // Arrange
            final String owner = subject();
            final String ada = subject();
            final String bob = subject();
            final String ref = connectedProject(owner, ada);
            projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(bob), true).andExpect(status().isOk());
            stubPerson(ada, "ada", true);
            stubPerson(bob, "bob", true);
            final String thread = requestChange(ref, owner);
            final String body = withMentions(reply("Hi @ada"), mention(ada, 3, 7));
            comments().replyToChangeRequestThread(ref, SHA, owner, thread, body, "replay-" + thread, null).andExpect(status().isOk());
            projects().removeProjectMember(ref, owner, ada, true).andExpect(status().isNoContent());
            // Act
            final ResultActions retry = comments().replyToChangeRequestThread(ref, SHA, owner, thread, body, "replay-" + thread, null);
            // Assert
            retry.andExpect(status().isOk()).andExpect(jsonPath("$.messages.length()").value(2))
                    .andExpect(jsonPath("$.messages[1].mentions.length()").value(1));
            comments().replyToChangeRequestThread(ref, SHA, owner, thread, withMentions(reply("Hi @ada"), mention(bob, 3, 7)), "replay-" + thread, null)
                    .andExpect(status().isConflict());
            comments().replyToChangeRequestThread(ref, SHA, owner, thread, body, null, null).andExpect(status().isBadRequest());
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
        if (member != null) {
            projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(member), true).andExpect(status().isOk());
        }
        return ref;
    }
}
