package com.specmorrow.review;

import java.util.Map;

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
import static com.specmorrow.review.CommentITestFixture.reply;
import static com.specmorrow.review.MentionITestFixture.mention;
import static com.specmorrow.review.MentionITestFixture.stubPerson;
import static com.specmorrow.review.MentionITestFixture.withMentions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("ListMyReviewMentions")
class ListMyReviewMentionsTest extends BaseIntegrationTest {
    private static final String SHA = ReviewITestFixture.SHA;
    private static final String BASELINE_REQUEST =
            "{\"path\":\"specs/project/spec.md\",\"requirement\":\"Imported\",\"decision\":\"CHANGES_REQUESTED\",\"reason\":\"Baseline fix\"}";

    @MockitoBean
    private GitHubInstallationTokenService tokens;

    @Nested
    @DisplayName("listMyReviewMentions")
    class ListMentions {
        @Test
        @DisplayName("Should list the caller's mentions across projects newest first with their source context and current thread status")
        void listsAcrossProjects() throws Exception {
            // Arrange
            final String owner = subject();
            final String ada = subject();
            final String bob = subject();
            stubPerson(owner, "otto", true);
            stubPerson(ada, "ada", true);
            stubPerson(bob, "bob", true);
            final String first = connectedProject(owner, ada, bob);
            final String second = connectedProject(owner, ada, null);
            final String thread = mentionInDiscussion(first, owner, ada, "Ask @ada");
            mentionInDiscussion(second, owner, ada, "Also @ada");
            mentionInDiscussion(first, owner, bob, "Ask @bob");
            comments().updateChangeRequestThreadStatus(first, SHA, owner, thread, CommentITestFixture.status("RESOLVED"), null, null).andExpect(status().isOk());
            stubPerson(ada, "adeline", true);
            // Act
            final ResultActions response = reviews().listMyReviewMentions(ada, false, null, null);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                    .andExpect(header().string("X-Total-Count", "2")).andExpect(header().string("X-Has-Next-Page", "false"))
                    .andExpect(jsonPath("$[0].projectRef").value(second)).andExpect(jsonPath("$[0].excerpt").value("Also @ada"))
                    .andExpect(jsonPath("$[1].projectRef").value(first)).andExpect(jsonPath("$[1].thread").value(thread))
                    .andExpect(jsonPath("$[1].message").isString()).andExpect(jsonPath("$[1].author.subject").value(owner))
                    .andExpect(jsonPath("$[1].changePath").value(CHANGE)).andExpect(jsonPath("$[1].path").value(ReviewITestFixture.PATH))
                    .andExpect(jsonPath("$[1].requirement").value("First")).andExpect(jsonPath("$[1].commitSha").value(SHA))
                    .andExpect(jsonPath("$[1].sourceRepository").value(1234)).andExpect(jsonPath("$[1].pullRequest").doesNotExist())
                    .andExpect(jsonPath("$[1].threadStatus").value("RESOLVED")).andExpect(jsonPath("$[1].outdated").value(false));
            comments().listChangeRequestThreads(first, SHA, owner, CHANGE)
                    .andExpect(jsonPath("$[?(@.ref == '" + thread + "')].messages[0].mentions[0].username").value("ada"));
            reviews().listMyReviewMentions(subject(), false, null, null).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
            reviews().listMyReviewMentions(null, false, null, null).andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Should page newest first with deterministic order and paging headers")
        void pagesMentions() throws Exception {
            // Arrange
            final String owner = subject();
            final String ada = subject();
            stubPerson(owner, "otto", true);
            stubPerson(ada, "ada", true);
            final String ref = connectedProject(owner, ada, null);
            final String thread = mentionInDiscussion(ref, owner, ada, "One @ada");
            comments().replyToChangeRequestThread(ref, SHA, owner, thread, withMentions(reply("Two @ada"), mention(ada, 4, 8)), null, null).andExpect(status().isOk());
            comments().replyToChangeRequestThread(ref, SHA, owner, thread, withMentions(reply("Three @ada"), mention(ada, 6, 10)), null, null).andExpect(status().isOk());
            // Act
            final ResultActions first = reviews().listMyReviewMentions(ada, false, 0, 2);
            final ResultActions second = reviews().listMyReviewMentions(ada, false, 1, 2);
            // Assert
            first.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[0].excerpt").value("Three @ada"))
                    .andExpect(jsonPath("$[1].excerpt").value("Two @ada")).andExpect(header().string("X-Total-Count", "3"))
                    .andExpect(header().string("X-Has-Next-Page", "true")).andExpect(header().string("X-Size", "2"));
            second.andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].excerpt").value("One @ada"))
                    .andExpect(header().string("X-Has-Next-Page", "false"));
            reviews().listMyReviewMentions(ada, false, 0, 500).andExpect(header().string("X-Size", "100"));
        }

        @Test
        @DisplayName("Should hide mentions after the caller leaves the project unless an administrator still reads it")
        void hidesRevokedProjects() throws Exception {
            // Arrange
            final String owner = subject();
            final String ada = subject();
            stubPerson(owner, "otto", true);
            stubPerson(ada, "ada", true);
            final String ref = connectedProject(owner, ada, null);
            mentionInDiscussion(ref, owner, ada, "Ask @ada");
            // Act
            projects().removeProjectMember(ref, owner, ada, true).andExpect(status().isNoContent());
            // Assert
            reviews().listMyReviewMentions(ada, false, null, null).andExpect(jsonPath("$.length()").value(0))
                    .andExpect(header().string("X-Total-Count", "0"));
            reviews().listMyReviewMentions(ada, true, null, null).andExpect(jsonPath("$.length()").value(1));
        }

        @Test
        @DisplayName("Should mark changed requirements outdated and omit mentions once their change is archived")
        void followsTheSource() throws Exception {
            // Arrange
            final String owner = subject();
            final String ada = subject();
            stubPerson(owner, "otto", true);
            stubPerson(ada, "ada", true);
            final String ref = connectedProject(owner, ada, null);
            mentionInDiscussion(ref, owner, ada, "Ask @ada");
            final String changed = ReviewITestFixture.stubRepository(ReviewITestFixture.DELTA.replace("SHALL work", "SHALL change"));
            openSpecs().syncOpenSpecSnapshot(ref, owner, null).andExpect(status().isOk());
            // Act
            final ResultActions outdated = reviews().listMyReviewMentions(ada, false, null, null);
            GitHubITestFixture.stubRepository(Map.of("openspec/specs/project/spec.md", "### Requirement: Imported\n\nThe system SHALL import this spec.\n",
                    "openspec/changes/archive/2026-10-23-demo/specs/project/spec.md", ReviewITestFixture.DELTA));
            openSpecs().syncOpenSpecSnapshot(ref, owner, null).andExpect(status().isOk());
            // Assert
            outdated.andExpect(jsonPath("$[0].commitSha").value(changed)).andExpect(jsonPath("$[0].outdated").value(true));
            reviews().listMyReviewMentions(ada, false, null, null).andExpect(jsonPath("$.length()").value(0));
        }

        @Test
        @DisplayName("Should list the caller's own change request once, even when it mentions them, but not requests entered for a teammate or discussions")
        void listsOwnRequests() throws Exception {
            // Arrange
            final String owner = subject();
            final String ada = subject();
            final String bob = subject();
            stubPerson(owner, "otto", true);
            stubPerson(ada, "ada", true);
            stubPerson(bob, "bob", true);
            final String ref = connectedProject(owner, ada, bob);
            reviews().recordRequirementDecision(ref, SHA, ada, withMentions(ReviewITestFixture.decision("First", "CHANGES_REQUESTED", "Fix @ada"),
                    mention(ada, 4, 8)), "own-" + ref).andExpect(status().isOk());
            reviews().recordRequirementDecision(ref, SHA, ada, CommentITestFixture.withRequester(ReviewITestFixture.decision("Second", "CHANGES_REQUESTED"), bob),
                    "behalf-" + ref).andExpect(status().isOk());
            comments().startDiscussionThread(ref, SHA, ada, discussion("First", "Plain question"), null, null).andExpect(status().isOk());
            // Act
            final ResultActions response = reviews().listMyReviewMentions(ada, false, null, null);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1)).andExpect(header().string("X-Total-Count", "1"))
                    .andExpect(jsonPath("$[0].reason").value("OWN_REQUEST")).andExpect(jsonPath("$[0].author.subject").value(ada))
                    .andExpect(jsonPath("$[0].excerpt").value("Fix @ada")).andExpect(jsonPath("$[0].requirement").value("First"))
                    .andExpect(jsonPath("$[0].threadKind").value("CHANGE_REQUEST")).andExpect(jsonPath("$[0].threadStatus").value("OPEN"));
            reviews().listMyReviewMentions(bob, false, null, null).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].reason").value("REQUESTER")).andExpect(jsonPath("$[0].requirement").value("Second"));
        }

        @Test
        @DisplayName("Should keep a resolved own change request and omit it after the caller leaves the project")
        void followsOwnRequests() throws Exception {
            // Arrange
            final String owner = subject();
            final String ada = subject();
            stubPerson(owner, "otto", true);
            stubPerson(ada, "ada", true);
            final String ref = connectedProject(owner, ada, null);
            reviews().recordRequirementDecision(ref, SHA, ada, ReviewITestFixture.decision("First", "CHANGES_REQUESTED"), "own-" + ref).andExpect(status().isOk());
            final String thread = JsonPath.read(reviews().listMyReviewMentions(ada, false, null, null).andReturn().getResponse().getContentAsString(), "$[0].thread");
            comments().updateChangeRequestThreadStatus(ref, SHA, ada, thread, CommentITestFixture.status("RESOLVED"), null, null).andExpect(status().isOk());
            // Act
            final ResultActions resolved = reviews().listMyReviewMentions(ada, false, null, null);
            projects().removeProjectMember(ref, owner, ada, true).andExpect(status().isNoContent());
            // Assert
            resolved.andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].reason").value("OWN_REQUEST"))
                    .andExpect(jsonPath("$[0].threadStatus").value("RESOLVED"));
            reviews().listMyReviewMentions(ada, false, null, null).andExpect(jsonPath("$.length()").value(0))
                    .andExpect(header().string("X-Total-Count", "0"));
        }

        @Test
        @DisplayName("Should list change requests on the caller's changes, but not discussions on them or baseline change requests")
        void listsRequestsOnMyChanges() throws Exception {
            // Arrange
            final String owner = subject();
            final String ada = subject();
            final String bob = subject();
            stubPerson(owner, "otto", true);
            stubPerson(ada, "ada", true);
            stubPerson(bob, "bob", true);
            final String ref = connectedProject(owner, ada, bob);
            reviews().setChangeRequester(ref, owner, true, "demo", ada, null).andExpect(status().isOk());
            reviews().recordRequirementDecision(ref, SHA, bob, ReviewITestFixture.decision("First", "CHANGES_REQUESTED", "Fix it"), "cr-" + ref)
                    .andExpect(status().isOk());
            comments().startDiscussionThread(ref, SHA, bob, discussion("Second", "Plain question"), null, null).andExpect(status().isOk());
            reviews().recordRequirementDecision(ref, SHA, bob, BASELINE_REQUEST, "baseline-" + ref).andExpect(status().isOk());
            // Act
            final ResultActions response = reviews().listMyReviewMentions(ada, false, null, null);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1)).andExpect(header().string("X-Total-Count", "1"))
                    .andExpect(jsonPath("$[0].reason").value("MY_CHANGE")).andExpect(jsonPath("$[0].author.subject").value(bob))
                    .andExpect(jsonPath("$[0].excerpt").value("Fix it")).andExpect(jsonPath("$[0].changePath").value(CHANGE))
                    .andExpect(jsonPath("$[0].requirement").value("First")).andExpect(jsonPath("$[0].threadKind").value("CHANGE_REQUEST"))
                    .andExpect(jsonPath("$[0].threadStatus").value("OPEN"));
        }

        @Test
        @DisplayName("Should move change requests on a change to its new requester and drop them once the requester is cleared")
        void followsTheChangeRequester() throws Exception {
            // Arrange
            final String owner = subject();
            final String ada = subject();
            final String bob = subject();
            stubPerson(owner, "otto", true);
            stubPerson(ada, "ada", true);
            stubPerson(bob, "bob", true);
            final String ref = connectedProject(owner, ada, bob);
            reviews().setChangeRequester(ref, owner, true, "demo", ada, null).andExpect(status().isOk());
            reviews().recordRequirementDecision(ref, SHA, bob, ReviewITestFixture.decision("First", "CHANGES_REQUESTED"), "cr-" + ref).andExpect(status().isOk());
            // Act
            reviews().setChangeRequester(ref, owner, true, "demo", owner, null).andExpect(status().isOk());
            final ResultActions previous = reviews().listMyReviewMentions(ada, false, null, null);
            final ResultActions current = reviews().listMyReviewMentions(owner, false, null, null);
            reviews().setChangeRequester(ref, owner, true, "demo", null, null).andExpect(status().isOk());
            // Assert
            previous.andExpect(jsonPath("$.length()").value(0));
            current.andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].reason").value("MY_CHANGE"));
            reviews().listMyReviewMentions(owner, false, null, null).andExpect(jsonPath("$.length()").value(0));
        }

        @Test
        @DisplayName("Should list each message once with its first reason: own request before the caller's change, the caller's change before a mention")
        void ranksReasons() throws Exception {
            // Arrange
            final String owner = subject();
            final String ada = subject();
            final String bob = subject();
            stubPerson(owner, "otto", true);
            stubPerson(ada, "ada", true);
            stubPerson(bob, "bob", true);
            final String ref = connectedProject(owner, ada, bob);
            reviews().setChangeRequester(ref, owner, true, "demo", ada, null).andExpect(status().isOk());
            reviews().recordRequirementDecision(ref, SHA, ada, ReviewITestFixture.decision("First", "CHANGES_REQUESTED"), "own-" + ref).andExpect(status().isOk());
            reviews().recordRequirementDecision(ref, SHA, bob, withMentions(ReviewITestFixture.decision("Second", "CHANGES_REQUESTED", "Ask @ada"),
                    mention(ada, 4, 8)), "mention-" + ref).andExpect(status().isOk());
            // Act
            final ResultActions response = reviews().listMyReviewMentions(ada, false, null, null);
            // Assert
            response.andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[0].requirement").value("Second")).andExpect(jsonPath("$[0].reason").value("MY_CHANGE"))
                    .andExpect(jsonPath("$[1].requirement").value("First")).andExpect(jsonPath("$[1].reason").value("OWN_REQUEST"));
        }

        @Test
        @DisplayName("Should list a reviewer's change request once for the requester a linked change request gives the change, until a requester is assigned")
        void followsTheDerivedRequester() throws Exception {
            // Arrange
            final String owner = subject();
            final String ada = subject();
            final String bob = subject();
            stubPerson(owner, "otto", true);
            stubPerson(ada, "ada", true);
            stubPerson(bob, "bob", true);
            final String ref = connectedProject(owner, ada, bob);
            reviews().recordRequirementDecision(ref, SHA, ada, ReviewITestFixture.decision("First", "CHANGES_REQUESTED"), "own-" + ref).andExpect(status().isOk());
            linkProposal(ref, "demo", threadOf(ref, ada, "First"));
            reviews().recordRequirementDecision(ref, SHA, bob, ReviewITestFixture.decision("Second", "CHANGES_REQUESTED"), "other-" + ref).andExpect(status().isOk());
            // Act
            final ResultActions derived = reviews().listMyReviewMentions(ada, false, null, null);
            reviews().setChangeRequester(ref, owner, true, "demo", bob, null).andExpect(status().isOk());
            final ResultActions assigned = reviews().listMyReviewMentions(ada, false, null, null);
            // Assert
            derived.andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[0].requirement").value("Second"))
                    .andExpect(jsonPath("$[0].reason").value("MY_CHANGE")).andExpect(jsonPath("$[1].reason").value("OWN_REQUEST"));
            assigned.andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].reason").value("OWN_REQUEST"));
            reviews().listMyReviewMentions(bob, false, null, null).andExpect(jsonPath("$.length()").value(2));
        }
    }

    /** The thread reference of the change request on {@code requirement}, read as {@code subject}. */
    private String threadOf(final String ref, final String subject, final String requirement) throws Exception {
        final String threads = comments().listChangeRequestThreads(ref, SHA, subject, CHANGE).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        final java.util.List<String> refs = JsonPath.read(threads, "$[?(@.requirement=='" + requirement + "')].ref");
        return refs.get(0);
    }

    private String mentionInDiscussion(final String ref, final String author, final String recipient, final String body) throws Exception {
        final int start = body.indexOf('@');
        final int end = body.indexOf(' ', start) < 0 ? body.length() : body.indexOf(' ', start);
        return JsonPath.read(comments().startDiscussionThread(ref, SHA, author, withMentions(discussion("First", body), mention(recipient, start, end)), null, null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.ref");
    }

    private ReviewApiTestClient reviews() {
        return new ReviewApiTestClient(mockMvc, this::token);
    }

    private CommentApiTestClient comments() {
        return new CommentApiTestClient(mockMvc, this::token);
    }

    private String connectedProject(final String owner, final String member, final String other) throws Exception {
        ReviewITestFixture.stubRepository(ReviewITestFixture.DELTA);
        when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
        final String ref = projects().createOwnedProject(owner);
        projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null).andExpect(status().isOk());
        for (final String subject : new String[] {member, other}) {
            if (subject != null) {
                projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(subject), true).andExpect(status().isOk());
            }
        }
        return ref;
    }
}
