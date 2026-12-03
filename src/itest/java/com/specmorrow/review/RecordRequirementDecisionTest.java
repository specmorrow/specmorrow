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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

import static com.specmorrow.review.MentionITestFixture.mention;
import static com.specmorrow.review.MentionITestFixture.stubPerson;
import static com.specmorrow.review.MentionITestFixture.withMentions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("RecordRequirementDecision")
class RecordRequirementDecisionTest extends BaseIntegrationTest {
    @org.springframework.beans.factory.annotation.Autowired
    private com.specmorrow.review.repository.RequirementDecisionRepository decisions;

    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.transaction.support.TransactionTemplate transactions;

    @MockitoBean
    private GitHubInstallationTokenService tokens;

    @Nested
    @DisplayName("recordRequirementDecision")
    class RecordDecision {
        @Test
        @DisplayName("Should count the latest outcome once when a member replaces a decision")
        void replacesTeamDecision() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            final ReviewApiTestClient reviews = new ReviewApiTestClient(mockMvc, RecordRequirementDecisionTest.this::token);
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("First", "APPROVED")).andExpect(status().isOk());
            // Act
            final ResultActions updated = reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("First", "REJECTED"));
            final String member = subject();
            projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(member), true).andExpect(status().isOk());
            final ResultActions complete = reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, member, ReviewITestFixture.decision("Second", "APPROVED"));
            // Assert
            updated.andExpect(status().isOk()).andExpect(jsonPath("$.recorded").value(1))
                    .andExpect(jsonPath("$.requirements[0].decidedBy.subject").value(owner))
                    .andExpect(jsonPath("$.requirements[0].decidedBy.displayName").value(owner))
                    .andExpect(jsonPath("$.requirements[0].decidedAt").isString())
                    .andExpect(jsonPath("$.approved").value(0)).andExpect(jsonPath("$.rejected").value(1))
                    .andExpect(jsonPath("$.status").value("IN_REVIEW"));
            complete.andExpect(status().isOk()).andExpect(jsonPath("$.recorded").value(2))
                    .andExpect(jsonPath("$.pending").value(0)).andExpect(jsonPath("$.status").value("MIXED"));
            org.assertj.core.api.Assertions.assertThat(eventCount(ref)).isEqualTo(3);
        }

        @Test
        @DisplayName("Should keep the requirement text of a change request on a baseline requirement")
        void keepsBaselineRequestedText() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            final ReviewApiTestClient reviews = new ReviewApiTestClient(mockMvc, RecordRequirementDecisionTest.this::token);
            final String body = "{\"path\":\"specs/project/spec.md\",\"requirement\":\"Imported\",\"decision\":\"CHANGES_REQUESTED\",\"reason\":\""
                    + ReviewITestFixture.REASON + "\",\"quote\":\"SHALL import\"}";
            // Act
            final ResultActions response = reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, body);
            // Assert
            response.andExpect(status().isOk());
            new CommentApiTestClient(mockMvc, RecordRequirementDecisionTest.this::token).listChangeRequestThreads(ref, ReviewITestFixture.SHA, owner, "specs/project")
                    .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].quote").value("SHALL import"))
                    .andExpect(jsonPath("$[0].requestedText").value(org.hamcrest.Matchers.containsString("The system SHALL import this spec.")));
        }

        @Test
        @DisplayName("Should retain deleted decisions but exclude them from review summaries")
        void excludesDeletedDecisions() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            final ReviewApiTestClient reviews = new ReviewApiTestClient(mockMvc, RecordRequirementDecisionTest.this::token);
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("First", "APPROVED")).andExpect(status().isOk());
            transactions.executeWithoutResult(transaction -> {
                final com.specmorrow.review.entity.RequirementDecision decision = decisions.findAll().stream()
                        .filter(item -> item.getProject().getInternalRef().equals(ref)).findFirst().orElseThrow();
                decision.delete(java.time.Instant.now());
                decisions.saveAndFlush(decision);
            });
            // Act
            final ResultActions response = reviews.listChangeReviews(ref, ReviewITestFixture.SHA, owner);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$[0].recorded").value(0))
                    .andExpect(jsonPath("$[0].pending").value(2));
            org.assertj.core.api.Assertions.assertThat(decisions.findAll().stream()
                    .filter(item -> item.isDeleted())).isNotEmpty();
        }

        @Test
        @DisplayName("Should retain only unchanged requirement decisions when the source changes")
        void invalidatesChangedContent() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            final ReviewApiTestClient reviews = new ReviewApiTestClient(mockMvc, RecordRequirementDecisionTest.this::token);
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("First", "APPROVED")).andExpect(status().isOk());
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("Second", "APPROVED")).andExpect(status().isOk());
            final String sha = ReviewITestFixture.stubRepository(ReviewITestFixture.DELTA.replace("SHALL work", "SHALL change"));
            openSpecs().syncOpenSpecSnapshot(ref, owner, null).andExpect(status().isOk());
            // Act
            final ResultActions response = reviews.listChangeReviews(ref, sha, owner);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$[0].approved").value(1))
                    .andExpect(jsonPath("$[0].pending").value(1));
        }

        @Test
        @DisplayName("Should reject invalid bodies and inaccessible anchors without recording decisions")
        void rejectsInvalidTargets() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            final ReviewApiTestClient reviews = new ReviewApiTestClient(mockMvc, RecordRequirementDecisionTest.this::token);
            // Act / Assert
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, "{}").andExpect(status().isBadRequest())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().contentTypeCompatibleWith("application/problem+json"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.errors").isArray());
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("Unknown", "APPROVED")).andExpect(status().isNotFound());
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("First", "APPROVED").replace("changes/demo", "changes/archive/old")).andExpect(status().isNotFound());
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, subject(), ReviewITestFixture.decision("First", "APPROVED")).andExpect(status().isNotFound());
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, null, ReviewITestFixture.decision("First", "APPROVED")).andExpect(status().isUnauthorized());
            // An administrator who is not a member can read the project but not decide on it.
            reviews.recordRequirementDecisionAs(ref, ReviewITestFixture.SHA, token(subject(), true), ReviewITestFixture.decision("First", "APPROVED")).andExpect(status().isForbidden());
            reviews.listChangeReviews(ref, ReviewITestFixture.SHA, owner).andExpect(jsonPath("$[0].recorded").value(0));
            org.assertj.core.api.Assertions.assertThat(eventCount(ref)).isZero();
        }

        @Test
        @DisplayName("Should replay the original outcome and scope-check key mismatches when a request is retried")
        void replaysScopedOutcome() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            final ReviewApiTestClient reviews = new ReviewApiTestClient(mockMvc, RecordRequirementDecisionTest.this::token);
            final String key = subject();
            final String body = ReviewITestFixture.decision("First", "APPROVED");
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, body, key).andExpect(status().isOk());
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("Second", "APPROVED")).andExpect(status().isOk());
            // Act
            final ResultActions replay = reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, body, key);
            final ResultActions mismatch = reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("First", "REJECTED"), key);
            final String other = connectedProject(owner);
            final ResultActions otherScope = reviews.recordRequirementDecision(other, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("First", "REJECTED"), key);
            // Assert
            replay.andExpect(status().isOk()).andExpect(jsonPath("$.recorded").value(1));
            mismatch.andExpect(status().isConflict());
            otherScope.andExpect(status().isNotFound());
            org.assertj.core.api.Assertions.assertThat(eventCount(ref)).isEqualTo(2);
            org.assertj.core.api.Assertions.assertThat(eventCount(other)).isZero();
        }

        @ParameterizedTest
        @ValueSource(strings = {"REJECTED", "CHANGES_REQUESTED"})
        @DisplayName("Should reject a change request or rejection without a reason and leave the idempotency key unused")
        void requiresReason(final String outcome) throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            final ReviewApiTestClient reviews = new ReviewApiTestClient(mockMvc, RecordRequirementDecisionTest.this::token);
            final String key = java.util.UUID.randomUUID().toString();
            // Act / Assert
            for (final String body : new String[] {ReviewITestFixture.decision("First", outcome, null), ReviewITestFixture.decision("First", outcome, "   ")}) {
                reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, body, key).andExpect(status().isBadRequest())
                        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().contentTypeCompatibleWith("application/problem+json"))
                        .andExpect(jsonPath("$.errors[0]").value("A reason is required to request changes or reject a requirement"));
            }
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("First", outcome, "x".repeat(2001))).andExpect(status().isBadRequest());
            reviews.listChangeReviews(ref, ReviewITestFixture.SHA, owner).andExpect(jsonPath("$[0].recorded").value(0));
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("First", outcome), key)
                    .andExpect(status().isOk()).andExpect(jsonPath("$.recorded").value(1));
        }

        @Test
        @DisplayName("Should store the trimmed reason and return it in the summary and audit trail")
        void storesReason() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            final ReviewApiTestClient reviews = new ReviewApiTestClient(mockMvc, RecordRequirementDecisionTest.this::token);
            // Act
            final ResultActions rejected = reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("First", "REJECTED", "  Conflicts with SP-PR-0003 "));
            final ResultActions approved = reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("Second", "APPROVED", "  "));
            // Assert
            rejected.andExpect(status().isOk()).andExpect(jsonPath("$.requirements[0].reason").value("Conflicts with SP-PR-0003"));
            approved.andExpect(status().isOk()).andExpect(jsonPath("$.requirements[1].decision").value("APPROVED")).andExpect(jsonPath("$.requirements[1].reason").doesNotExist());
            reviews.listChangeDecisionHistory(ref, ReviewITestFixture.SHA, owner, "changes/demo").andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].reason").doesNotExist()).andExpect(jsonPath("$[1].reason").value("Conflicts with SP-PR-0003"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"APPROVED", "REJECTED", "CHANGES_REQUESTED"})
        @DisplayName("Should derive the completed status when all requirements share an outcome")
        void derivesCompletedStatus(final String outcome) throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);
            final ReviewApiTestClient reviews = new ReviewApiTestClient(mockMvc, RecordRequirementDecisionTest.this::token);
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("First", outcome)).andExpect(status().isOk());
            // Act
            final ResultActions response = reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, ReviewITestFixture.decision("Second", outcome));
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.status").value(outcome))
                    .andExpect(jsonPath("$.recorded").value(2)).andExpect(jsonPath("$.pending").value(0));
        }

        @Test
        @DisplayName("Should save mentions in a change-request reason and refuse them on approvals and rejections")
        void mentionsInChangeRequest() throws Exception {
            // Arrange
            final String owner = subject();
            final String ada = subject();
            final String ref = connectedProject(owner);
            projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(ada), true).andExpect(status().isOk());
            stubPerson(ada, "ada", true);
            final ReviewApiTestClient reviews = new ReviewApiTestClient(mockMvc, RecordRequirementDecisionTest.this::token);
            final CommentApiTestClient comments = new CommentApiTestClient(mockMvc, RecordRequirementDecisionTest.this::token);
            // Act
            final ResultActions requested = reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner,
                    withMentions(ReviewITestFixture.decision("First", "CHANGES_REQUESTED", "Check with @ada"), mention(ada, 11, 15)), "mention-" + ref);
            // Assert
            requested.andExpect(status().isOk());
            comments.listChangeRequestThreads(ref, ReviewITestFixture.SHA, owner, CommentITestFixture.CHANGE)
                    .andExpect(jsonPath("$[0].messages[0].mentions[0].subject").value(ada));
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner,
                    withMentions(ReviewITestFixture.decision("First", "CHANGES_REQUESTED", "Check with @ada"), mention(ada, 11, 15)), "mention-" + ref)
                    .andExpect(status().isOk());
            reviews.listMyReviewMentions(ada, false, null, null).andExpect(jsonPath("$.length()").value(1));
            for (final String outcome : new String[] {"APPROVED", "REJECTED"}) {
                reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner,
                        withMentions(ReviewITestFixture.decision("Second", outcome, "Ask @ada"), mention(ada, 4, 8)))
                        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0]").value("Mentions can only accompany a change request"));
            }
            org.assertj.core.api.Assertions.assertThat(eventCount(ref)).isEqualTo(1);
        }

        @Test
        @DisplayName("Should open a change request on behalf of a teammate while the decision stays with the recording member")
        void requestsOnBehalf() throws Exception {
            // Arrange
            final String owner = subject();
            final String grace = subject();
            final String ref = connectedProject(owner);
            projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(grace), true).andExpect(status().isOk());
            stubPerson(owner, "otto", true);
            stubPerson(grace, "grace", true);
            final ReviewApiTestClient reviews = new ReviewApiTestClient(mockMvc, RecordRequirementDecisionTest.this::token);
            final CommentApiTestClient comments = new CommentApiTestClient(mockMvc, RecordRequirementDecisionTest.this::token);
            final String body = CommentITestFixture.withRequester(ReviewITestFixture.decision("First", "CHANGES_REQUESTED"), grace);
            // Act
            final ResultActions requested = reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, body, "behalf-" + ref);
            // Assert
            requested.andExpect(status().isOk()).andExpect(jsonPath("$.requirements[0].decidedBy.subject").value(owner));
            comments.listChangeRequestThreads(ref, ReviewITestFixture.SHA, owner, CommentITestFixture.CHANGE)
                    .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].requestedBy.subject").value(grace))
                    .andExpect(jsonPath("$[0].enteredBy.subject").value(owner)).andExpect(jsonPath("$[0].messages[0].author.subject").value(owner))
                    .andExpect(jsonPath("$[0].messages[0].mentions.length()").value(0));
            reviews.listChangeDecisionHistory(ref, ReviewITestFixture.SHA, owner, CommentITestFixture.CHANGE)
                    .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].decidedBy.subject").value(owner));
            reviews.listMyReviewMentions(grace, false, null, null).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].reason").value("REQUESTER")).andExpect(jsonPath("$[0].author.subject").value(owner))
                    .andExpect(jsonPath("$[0].excerpt").value(ReviewITestFixture.REASON));
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner, body, "behalf-" + ref).andExpect(status().isOk());
            comments.listChangeRequestThreads(ref, ReviewITestFixture.SHA, owner, CommentITestFixture.CHANGE).andExpect(jsonPath("$.length()").value(1));
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner,
                    CommentITestFixture.withRequester(ReviewITestFixture.decision("First", "CHANGES_REQUESTED"), owner), "behalf-" + ref)
                    .andExpect(status().isConflict());
        }

        @Test
        @DisplayName("Should refuse an invalid requester or one named on an approval or rejection without recording anything")
        void refusesInvalidRequester() throws Exception {
            // Arrange
            final String owner = subject();
            final String disabled = subject();
            final String outsider = subject();
            final String ref = connectedProject(owner);
            projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(disabled), true).andExpect(status().isOk());
            stubPerson(owner, "otto", true);
            stubPerson(disabled, "dora", false);
            stubPerson(outsider, "olga", true);
            final ReviewApiTestClient reviews = new ReviewApiTestClient(mockMvc, RecordRequirementDecisionTest.this::token);
            final CommentApiTestClient comments = new CommentApiTestClient(mockMvc, RecordRequirementDecisionTest.this::token);
            final String key = "invalid-requester-" + ref;
            // Act / Assert
            for (final String requester : new String[] {disabled, outsider, "subject-unknown"}) {
                reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner,
                        CommentITestFixture.withRequester(ReviewITestFixture.decision("First", "CHANGES_REQUESTED"), requester), key)
                        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0]").value("The requester is not a member of this project"));
            }
            for (final String outcome : new String[] {"APPROVED", "REJECTED"}) {
                reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner,
                        CommentITestFixture.withRequester(ReviewITestFixture.decision("First", outcome), owner))
                        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0]").value("A requester can only accompany a change request"));
            }
            org.assertj.core.api.Assertions.assertThat(eventCount(ref)).isEqualTo(0);
            comments.listChangeRequestThreads(ref, ReviewITestFixture.SHA, owner, CommentITestFixture.CHANGE).andExpect(jsonPath("$.length()").value(0));
            reviews.recordRequirementDecision(ref, ReviewITestFixture.SHA, owner,
                    CommentITestFixture.withRequester(ReviewITestFixture.decision("First", "CHANGES_REQUESTED"), owner), key)
                    .andExpect(status().isOk());
            comments.listChangeRequestThreads(ref, ReviewITestFixture.SHA, owner, CommentITestFixture.CHANGE)
                    .andExpect(jsonPath("$[0].requestedBy.subject").value(owner)).andExpect(jsonPath("$[0].enteredBy").doesNotExist());
        }
    }

    /** Counts every persisted decision event of a project, including replaced ones. */
    private long eventCount(final String ref) {
        return transactions.execute(transaction -> decisions.findAll().stream()
                .filter(item -> item.getProject().getInternalRef().equals(ref)).count());
    }

    private String connectedProject(final String owner) throws Exception {
        ReviewITestFixture.stubRepository(ReviewITestFixture.DELTA);
        when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
        final String ref = projects().createOwnedProject(owner);
        projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null).andExpect(status().isOk());
        return ref;
    }
}
