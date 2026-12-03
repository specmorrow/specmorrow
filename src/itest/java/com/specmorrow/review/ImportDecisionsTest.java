package com.specmorrow.review;

import java.util.List;
import java.util.Map;
import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.CommentApiTestClient;
import com.specmorrow.ReviewApiTestClient;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.openspec.GitHubITestFixture;
import com.specmorrow.project.ProjectITestFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

import static com.specmorrow.review.DecisionImportITestFixture.CHANGE;
import static com.specmorrow.review.DecisionImportITestFixture.FIRST_HASH;
import static com.specmorrow.review.DecisionImportITestFixture.SECOND_HASH;
import static com.specmorrow.review.DecisionImportITestFixture.carryForward;
import static com.specmorrow.review.DecisionImportITestFixture.record;
import static com.specmorrow.review.DecisionImportITestFixture.request;
import static com.specmorrow.review.DecisionImportITestFixture.withFollowUp;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("ImportDecisions")
class ImportDecisionsTest extends BaseIntegrationTest {
    private static final String AT = "2026-09-30T08:00:00Z";
    private static final String LATER = "2026-10-01T08:00:00Z";
    // Before the fixture's default commit date, so no version predates a review at this time (SP-RV-0028).
    private static final String EARLY = "2025-12-01T00:00:00Z";

    @Autowired
    private com.specmorrow.review.repository.ExternalReviewerRepository reviewers;

    @MockitoBean
    private GitHubInstallationTokenService tokens;

    @Nested
    @DisplayName("importDecisions")
    class Import {
        @Test
        @DisplayName("Should import matched records attributed to mapped members, save the mapping and label the decisions")
        void importsWithMappings() throws Exception {
            // Arrange
            final String owner = subject();
            final String sha = DecisionImportITestFixture.stubRepository();
            final String ref = connectedProject(owner);
            DecisionImportITestFixture.stubAccount(owner, "Ada", "Lovelace");
            final ReviewApiTestClient reviews = reviews();
            final String admin = subject();
            // Act
            final ResultActions response = reviews.importDecisions(ref, sha, admin, true,
                    request(List.of(record("SA-T-0001", "approved", "Ada", AT, "Looks right", FIRST_HASH)), Map.of("Ada", owner), List.of()), null);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.records[0].classification").value("IMPORTED"));
            reviews.listChangeReviews(ref, sha, owner).andExpect(jsonPath("$[0].approved").value(1))
                    .andExpect(jsonPath("$[0].requirements[0].decidedBy.subject").value(owner))
                    .andExpect(jsonPath("$[0].requirements[0].decidedBy.displayName").value("Ada Lovelace"))
                    .andExpect(jsonPath("$[0].requirements[0].reason").value("Looks right"))
                    .andExpect(jsonPath("$[0].requirements[0].importSource").value(DecisionImportITestFixture.SOURCE))
                    .andExpect(jsonPath("$[0].requirements[0].externalDecidedAt").value(AT));
            reviews.listChangeDecisionHistory(ref, sha, owner, CHANGE).andExpect(jsonPath("$[0].importSource").value(DecisionImportITestFixture.SOURCE))
                    .andExpect(jsonPath("$[0].externalDecidedAt").value(AT)).andExpect(jsonPath("$[0].decidedBy.subject").value(owner));
            reviews.listChangeReviews(ref, sha, owner).andExpect(jsonPath("$[0].requirements[1].importSource").doesNotExist());
            reviews.previewDecisionImport(ref, sha, admin, true,
                    request(List.of(record("SA-T-0002", "approved", "Ada", AT, null, SECOND_HASH)), Map.of(), List.of()))
                    .andExpect(jsonPath("$.records[0].classification").value("MATCHED"))
                    .andExpect(jsonPath("$.reviewers[0].accountId").value(owner));
        }

        @Test
        @DisplayName("Should open a change-request thread with the author response as its first reply")
        void importsChangeRequestWithResponse() throws Exception {
            // Arrange
            final String owner = subject();
            final String author = subject();
            final String sha = DecisionImportITestFixture.stubRepository();
            final String ref = connectedProject(owner);
            projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(author), true).andExpect(status().isOk());
            DecisionImportITestFixture.stubAccount(owner, "Ada", "Lovelace");
            DecisionImportITestFixture.stubAccount(author, "Grace", "Hopper");
            final String body = request(List.of(withFollowUp(record("SA-T-0001", "change_requested", "Ada", AT, "Name the outcome", FIRST_HASH),
                    "response", "{\"respondedBy\":\"Grace\",\"respondedAt\":\"" + LATER + "\",\"note\":\"Done in the next commit\"}")),
                    Map.of("Ada", owner, "Grace", author), List.of());
            // Act
            final ResultActions response = reviews().importDecisions(ref, sha, subject(), true, body, null);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.records[0].classification").value("IMPORTED"))
                    .andExpect(jsonPath("$.records[0].decision").value("CHANGES_REQUESTED"));
            new CommentApiTestClient(mockMvc, ImportDecisionsTest.this::token).listChangeRequestThreads(ref, sha, owner, CHANGE)
                    .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].status").value("OPEN"))
                    .andExpect(jsonPath("$[0].requestedBy.subject").value(owner))
                    .andExpect(jsonPath("$[0].messages[0].body").value("Name the outcome"))
                    .andExpect(jsonPath("$[0].messages[1].kind").value("REPLY"))
                    .andExpect(jsonPath("$[0].messages[1].body").value("Done in the next commit"))
                    .andExpect(jsonPath("$[0].messages[1].author.displayName").value("Grace Hopper"));
            // SP-RV-0054: an imported request is listed in its requester's My reviews without any action by them.
            reviews().listMyReviewMentions(owner, false, null, null).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].reason").value("OWN_REQUEST")).andExpect(jsonPath("$[0].excerpt").value("Name the outcome"));
        }

        @Test
        @DisplayName("Should keep notes longer than an interactive reason in full on the decision, the thread and its reply")
        void importsLongNotes() throws Exception {
            // Arrange
            final String owner = subject();
            final String sha = DecisionImportITestFixture.stubRepository();
            final String ref = connectedProject(owner);
            DecisionImportITestFixture.stubAccount(owner, "Ada", "Lovelace");
            final String note = "n".repeat(5000);
            final String reply = "r".repeat(5000);
            final String body = request(List.of(withFollowUp(record("SA-T-0001", "change_requested", "Ada", AT, note, FIRST_HASH),
                    "response", "{\"respondedBy\":\"Ada\",\"respondedAt\":\"" + LATER + "\",\"note\":\"" + reply + "\"}")),
                    Map.of("Ada", owner), List.of());
            // Act
            final ResultActions response = reviews().importDecisions(ref, sha, subject(), true, body, null);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.records[0].classification").value("IMPORTED"));
            reviews().listChangeReviews(ref, sha, owner).andExpect(jsonPath("$[0].requirements[0].reason").value(note));
            new CommentApiTestClient(mockMvc, ImportDecisionsTest.this::token).listChangeRequestThreads(ref, sha, owner, CHANGE)
                    .andExpect(jsonPath("$[0].messages[0].body").value(note))
                    .andExpect(jsonPath("$[0].messages[1].body").value(reply));
        }

        @Test
        @DisplayName("Should approve a resolved record by its resolver and ignore the resolution of a request raised again")
        void importsResolutions() throws Exception {
            // Arrange
            final String owner = subject();
            final String sha = DecisionImportITestFixture.stubRepository();
            final String ref = connectedProject(owner);
            DecisionImportITestFixture.stubAccount(owner, "Ada", "Lovelace");
            final String resolution = "{\"resolvedBy\":\"Ada\",\"resolvedAt\":\"" + LATER + "\",\"note\":\"Outcome named\"}";
            final String body = request(List.of(
                    withFollowUp(record("SA-T-0001", "approved", "Ada", LATER, "Name the outcome", FIRST_HASH), "resolution", resolution),
                    withFollowUp(record("SA-T-0002", "change_requested", "Ada", AT, "Still vague", SECOND_HASH), "resolution", resolution)),
                    Map.of("Ada", owner), List.of());
            // Act
            final ResultActions response = reviews().importDecisions(ref, sha, subject(), true, body, null);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.records[0].decision").value("APPROVED"))
                    .andExpect(jsonPath("$.records[1].decision").value("CHANGES_REQUESTED"));
            reviews().listChangeReviews(ref, sha, owner).andExpect(jsonPath("$[0].requirements[0].decision").value("APPROVED"))
                    .andExpect(jsonPath("$[0].requirements[0].reason").value("Outcome named"))
                    .andExpect(jsonPath("$[0].requirements[1].decision").value("CHANGES_REQUESTED"));
        }

        @Test
        @DisplayName("Should import nothing on a re-run, apply a newer imported state and need opt-in for unverified content")
        void repeatsSafely() throws Exception {
            // Arrange
            final String owner = subject();
            final String sha = DecisionImportITestFixture.stubRepository();
            final String ref = connectedProject(owner);
            DecisionImportITestFixture.stubAccount(owner, "Ada", "Lovelace");
            final ReviewApiTestClient reviews = reviews();
            final String admin = subject();
            final String first = request(List.of(record("SA-T-0001", "approved", "Ada", AT, null, FIRST_HASH)), Map.of("Ada", owner), List.of());
            reviews.importDecisions(ref, sha, admin, true, first, null).andExpect(status().isOk());
            // Act
            final ResultActions rerun = reviews.importDecisions(ref, sha, admin, true, first, null);
            final ResultActions newer = reviews.importDecisions(ref, sha, admin, true,
                    request(List.of(record("SA-T-0001", "rejected", "Ada", LATER, "Changed my mind", FIRST_HASH)), Map.of(), List.of()), null);
            final ResultActions older = reviews.importDecisions(ref, sha, admin, true,
                    request(List.of(record("SA-T-0001", "approved", "Ada", "2026-09-01T08:00:00Z", null, FIRST_HASH)), Map.of(), List.of()), null);
            final String unverified = request(List.of(record("SA-T-0002", "approved", "Ada", AT, null, null)), Map.of(), List.of());
            final ResultActions skipped = reviews.importDecisions(ref, sha, admin, true, unverified, null);
            final ResultActions included = reviews.importDecisions(ref, sha, admin, true,
                    request(List.of(record("SA-T-0002", "approved", "Ada", AT, null, null)), Map.of(), List.of("SA-T-0002")), null);
            // Assert
            rerun.andExpect(jsonPath("$.records[0].classification").value("ALREADY_IMPORTED"));
            newer.andExpect(jsonPath("$.records[0].classification").value("IMPORTED"));
            older.andExpect(jsonPath("$.records[0].classification").value("ALREADY_DECIDED"));
            skipped.andExpect(jsonPath("$.records[0].classification").value("CONTENT_UNVERIFIED"));
            included.andExpect(jsonPath("$.records[0].classification").value("IMPORTED"));
            reviews.listChangeReviews(ref, sha, owner).andExpect(jsonPath("$[0].requirements[0].decision").value("REJECTED"))
                    .andExpect(jsonPath("$[0].approved").value(1)).andExpect(jsonPath("$[0].rejected").value(1));
        }

        @Test
        @DisplayName("Should replay a retried import and refuse a reused key with different content")
        void replaysRetries() throws Exception {
            // Arrange
            final String owner = subject();
            final String sha = DecisionImportITestFixture.stubRepository();
            final String ref = connectedProject(owner);
            DecisionImportITestFixture.stubAccount(owner, "Ada", "Lovelace");
            final String admin = subject();
            final String key = subject();
            final String body = request(List.of(record("SA-T-0001", "approved", "Ada", AT, null, FIRST_HASH)), Map.of("Ada", owner), List.of());
            reviews().importDecisions(ref, sha, admin, true, body, key).andExpect(status().isOk());
            // Act
            final ResultActions replay = reviews().importDecisions(ref, sha, admin, true, body, key);
            final ResultActions mismatch = reviews().importDecisions(ref, sha, admin, true,
                    request(List.of(record("SA-T-0002", "approved", "Ada", AT, null, SECOND_HASH)), Map.of("Ada", owner), List.of()), key);
            // Assert
            replay.andExpect(status().isOk()).andExpect(jsonPath("$.records[0].classification").value("IMPORTED"));
            mismatch.andExpect(status().isConflict());
            reviews().listChangeReviews(ref, sha, owner).andExpect(jsonPath("$[0].recorded").value(1));
        }

        @Test
        @DisplayName("Should reject an unknown account and non-administrators without writing anything")
        void rejectsWithoutWriting() throws Exception {
            // Arrange
            final String owner = subject();
            final String unknown = subject();
            final String sha = DecisionImportITestFixture.stubRepository();
            final String ref = connectedProject(owner);
            DecisionImportITestFixture.stubAccount(owner, "Ada", "Lovelace");
            DecisionImportITestFixture.stubUnknownAccount(unknown);
            final String name = "Unknown " + unknown;
            final String body = request(List.of(record("SA-T-0001", "approved", "Ada", AT, null, FIRST_HASH)), Map.of("Ada", owner, name, unknown), List.of());
            // Act
            final ResultActions invalid = reviews().importDecisions(ref, sha, subject(), true, body, null);
            final ResultActions member = reviews().importDecisions(ref, sha, owner, false, body, null);
            // Assert
            invalid.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0]").isString());
            member.andExpect(status().isForbidden());
            reviews().listChangeReviews(ref, sha, owner).andExpect(jsonPath("$[0].recorded").value(0));
            assertThat(reviewers.findAll()).noneMatch(item -> item.getName().equals(name));
        }
    }

    @Nested
    @DisplayName("importDecisions for baseline requirements")
    class Baseline {
        private static final String V1 = "## Requirements\n### Requirement: `SA-B-0001` Invoice\nThe system SHALL bill monthly.\n"
                + "### Requirement: `SA-B-0002` Refund\nThe system SHALL refund.\n### Requirement: `SA-T-0001` First\nOlder baseline text.\n";

        @Test
        @DisplayName("Should import current baseline wording as decisions, earlier wording as history, and prefer active changes")
        void importsBaseline() throws Exception {
            // Arrange
            final String owner = subject();
            GitHubITestFixture.stubRepository(Map.of("openspec/specs/billing/spec.md", V1, "openspec/" + ReviewITestFixture.PATH, DecisionImportITestFixture.DELTA));
            final String sha = GitHubITestFixture.remote().commit("refs/heads/main", Map.of("openspec/specs/billing/spec.md",
                    V1.replace("bill monthly", "bill weekly"), "openspec/" + ReviewITestFixture.PATH, DecisionImportITestFixture.DELTA));
            GitHubITestFixture.head(sha);
            final String ref = connectedProject(owner);
            DecisionImportITestFixture.stubAccount(owner, "Ada", "Lovelace");
            final String body = request(List.of(
                    record("SA-B-0001", "approved", "Ada", AT, null, DecisionImportITestFixture.hash("The system SHALL bill monthly.")),
                    record("SA-B-0002", "approved", "Ada", AT, null, DecisionImportITestFixture.hash("The system SHALL refund.")),
                    record("SA-B-0001", "rejected", "Ada", EARLY, "Nope", "000000000000"),
                    record("SA-T-0001", "approved", "Ada", AT, null, FIRST_HASH),
                    record("SA-B-0009", "approved", "Ada", AT, null, null)),
                    Map.of("Ada", owner), List.of());
            // Act
            final ResultActions response = reviews().importDecisions(ref, sha, subject(), true, body, null);
            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$.records[0].classification").value("IMPORTED"))
                    .andExpect(jsonPath("$.records[0].changePath").value("specs/billing"))
                    .andExpect(jsonPath("$.records[1].classification").value("IMPORTED"))
                    .andExpect(jsonPath("$.records[2].classification").value("CONTENT_UNVERIFIED"))
                    .andExpect(jsonPath("$.records[3].classification").value("IMPORTED"))
                    .andExpect(jsonPath("$.records[3].changePath").value(CHANGE))
                    .andExpect(jsonPath("$.records[4].classification").value("NO_ACTIVE_CHANGE"));
            reviews().listBaselineReviews(ref, sha, owner)
                    .andExpect(jsonPath("$[?(@.changePath == 'specs/billing')].requirements[0].decision").value("PENDING"))
                    .andExpect(jsonPath("$[?(@.changePath == 'specs/billing')].requirements[1].decision").value("APPROVED"))
                    .andExpect(jsonPath("$[?(@.changePath == 'specs/billing')].requirements[2].decision").value("PENDING"));
            reviews().listChangeDecisionHistory(ref, sha, owner, "specs/billing")
                    .andExpect(jsonPath("$[?(@.requirement == '`SA-B-0001` Invoice')].current").value(false));
        }

        @Test
        @DisplayName("Should classify a record on earlier baseline wording as HISTORICAL in the preview")
        void previewsHistorical() throws Exception {
            // Arrange
            final String owner = subject();
            GitHubITestFixture.stubRepository(Map.of("openspec/specs/billing/spec.md", V1));
            final String sha = GitHubITestFixture.remote().commit("refs/heads/main", Map.of("openspec/specs/billing/spec.md", V1.replace("bill monthly", "bill weekly")));
            GitHubITestFixture.head(sha);
            final String ref = connectedProject(owner);
            // Act
            final ResultActions response = reviews().previewDecisionImport(ref, sha, subject(), true, request(List.of(
                    record("SA-B-0001", "approved", "Ada", AT, null, DecisionImportITestFixture.hash("The system SHALL bill monthly."))),
                    Map.of("Ada", owner), List.of()));
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.records[0].classification").value("HISTORICAL"));
        }

        @Test
        @DisplayName("Should match an unverifiable hash by review date: current when unchanged, history when changed, unverified before any version")
        void matchesByReviewDate() throws Exception {
            // Arrange
            final String owner = subject();
            GitHubITestFixture.stubRepository(Map.of("openspec/specs/billing/spec.md", V1));
            final String sha = GitHubITestFixture.remote().commit("refs/heads/main",
                    Map.of("openspec/specs/billing/spec.md", V1.replace("bill monthly", "bill weekly")), "2026-10-10T00:00:00Z");
            GitHubITestFixture.head(sha);
            final String ref = connectedProject(owner);
            DecisionImportITestFixture.stubAccount(owner, "Ada", "Lovelace");
            final String body = request(List.of(
                    record("SA-B-0001", "approved", "Ada", AT, null, "aaaaaaaaaaaa"),
                    record("SA-B-0002", "approved", "Ada", AT, null, "aaaaaaaaaaaa"),
                    record("SA-B-0002", "rejected", "Ada", EARLY, "Too early", "aaaaaaaaaaaa")),
                    Map.of("Ada", owner), List.of());
            // Act
            final ResultActions preview = reviews().previewDecisionImport(ref, sha, subject(), true, body);
            final ResultActions response = reviews().importDecisions(ref, sha, subject(), true, body, null);
            // Assert
            preview.andExpect(status().isOk())
                    .andExpect(jsonPath("$.records[0].classification").value("HISTORICAL"))
                    .andExpect(jsonPath("$.records[0].matchedBy").value("REVIEW_DATE"))
                    .andExpect(jsonPath("$.records[1].classification").value("MATCHED"))
                    .andExpect(jsonPath("$.records[1].matchedBy").value("REVIEW_DATE"))
                    .andExpect(jsonPath("$.records[2].classification").value("CONTENT_UNVERIFIED"))
                    .andExpect(jsonPath("$.records[2].matchedBy").doesNotExist());
            response.andExpect(status().isOk()).andExpect(jsonPath("$.records[0].classification").value("IMPORTED"))
                    .andExpect(jsonPath("$.records[1].classification").value("IMPORTED"));
            reviews().listBaselineReviews(ref, sha, owner)
                    .andExpect(jsonPath("$[?(@.changePath == 'specs/billing')].requirements[0].decision").value("PENDING"))
                    .andExpect(jsonPath("$[?(@.changePath == 'specs/billing')].requirements[1].decision").value("APPROVED"));
        }

        @Test
        @DisplayName("Should find earlier wording by hash under the spec file's former path")
        void followsRenames() throws Exception {
            // Arrange
            final String owner = subject();
            GitHubITestFixture.stubRepository(Map.of("openspecs/specs/billing/spec.md", V1));
            final String sha = GitHubITestFixture.remote().commit("refs/heads/main",
                    Map.of("openspec/specs/billing/spec.md", V1.replace("bill monthly", "bill weekly")), "2026-10-10T00:00:00Z");
            GitHubITestFixture.head(sha);
            final String ref = connectedProject(owner);
            // Act
            final ResultActions response = reviews().previewDecisionImport(ref, sha, subject(), true, request(List.of(
                    record("SA-B-0001", "approved", "Ada", AT, null, DecisionImportITestFixture.hash("The system SHALL bill monthly."))),
                    Map.of("Ada", owner), List.of()));
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.records[0].classification").value("HISTORICAL"))
                    .andExpect(jsonPath("$.records[0].matchedBy").value("CONTENT_HASH"));
        }
    }

    @Nested
    @DisplayName("importDecisions with carryForward")
    class CarryForward {
        private static final String V1 = "## Requirements\n### Requirement: `SA-B-0001` Invoice\nThe system SHALL bill monthly.\n"
                + "### Requirement: `SA-B-0002` Refund\nThe system SHALL refund.\n";
        private static final String V2 = V1.replace("bill monthly", "bill weekly").replace("SHALL refund.", "SHALL refund in full.");
        private static final String MONTHLY = DecisionImportITestFixture.hash("The system SHALL bill monthly.");

        private String repository() {
            GitHubITestFixture.stubRepository(Map.of("openspec/specs/billing/spec.md", V1));
            final String sha = GitHubITestFixture.remote().commit("refs/heads/main", Map.of("openspec/specs/billing/spec.md", V2), "2026-10-10T00:00:00Z");
            GitHubITestFixture.head(sha);
            return sha;
        }

        @Test
        @DisplayName("Should carry only each requirement's newest record forward, keep older and superseded ones as history, and mark it on every read")
        void carriesNewestForward() throws Exception {
            // Arrange
            final String owner = subject();
            final String sha = repository();
            final String ref = connectedProject(owner);
            DecisionImportITestFixture.stubAccount(owner, "Ada", "Lovelace");
            final String body = carryForward(request(List.of(
                    record("SA-B-0001", "approved", "Ada", AT, null, MONTHLY),
                    record("SA-B-0001", "change_requested", "Ada", LATER, "Name the billing day", MONTHLY),
                    record("SA-B-0002", "rejected", "Ada", AT, "Partial only", DecisionImportITestFixture.hash("The system SHALL refund.")),
                    record("SA-B-0002", "approved", "Ada", LATER, null, DecisionImportITestFixture.hash("The system SHALL refund in full."))),
                    Map.of("Ada", owner), List.of()));
            // Act
            final ResultActions preview = reviews().previewDecisionImport(ref, sha, subject(), true, body);
            final ResultActions response = reviews().importDecisions(ref, sha, subject(), true, body, null);
            // Assert
            preview.andExpect(status().isOk())
                    .andExpect(jsonPath("$.records[0].classification").value("HISTORICAL"))
                    .andExpect(jsonPath("$.records[0].carriedForward").value(false))
                    .andExpect(jsonPath("$.records[1].classification").value("HISTORICAL"))
                    .andExpect(jsonPath("$.records[1].carriedForward").value(true))
                    .andExpect(jsonPath("$.records[2].carriedForward").value(false))
                    .andExpect(jsonPath("$.records[3].classification").value("MATCHED"));
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$.records[*].classification").value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("IMPORTED"))))
                    .andExpect(jsonPath("$.records[1].carriedForward").value(true));
            reviews().listBaselineReviews(ref, sha, owner)
                    .andExpect(jsonPath("$[0].requirements[0].decision").value("CHANGES_REQUESTED"))
                    .andExpect(jsonPath("$[0].requirements[0].carriedForward").value(true))
                    .andExpect(jsonPath("$[0].requirements[0].importSource").value(DecisionImportITestFixture.SOURCE))
                    .andExpect(jsonPath("$[0].requirements[1].decision").value("APPROVED"))
                    .andExpect(jsonPath("$[0].requirements[1].carriedForward").doesNotExist());
            reviews().listChangeDecisionHistory(ref, sha, owner, "specs/billing")
                    .andExpect(jsonPath("$[?(@.carriedForward == true)].current").value(true))
                    .andExpect(jsonPath("$[?(@.carriedForward == true)].decision").value("CHANGES_REQUESTED"))
                    .andExpect(jsonPath("$[?(@.decision == 'APPROVED' && @.requirement == '`SA-B-0001` Invoice')].current").value(false));
            new CommentApiTestClient(mockMvc, ImportDecisionsTest.this::token).listChangeRequestThreads(ref, sha, owner, "specs/billing")
                    .andExpect(jsonPath("$[0].requirement").value("`SA-B-0001` Invoice"))
                    .andExpect(jsonPath("$[0].outdated").value(true))
                    .andExpect(jsonPath("$[0].requestedText").value(org.hamcrest.Matchers.containsString("bill monthly")));
        }

        @Test
        @DisplayName("Should carry a record matched by review date forward on the current text")
        void carriesReviewDateMatchForward() throws Exception {
            // Arrange
            final String owner = subject();
            final String sha = repository();
            final String ref = connectedProject(owner);
            DecisionImportITestFixture.stubAccount(owner, "Ada", "Lovelace");
            // Act
            final ResultActions response = reviews().importDecisions(ref, sha, subject(), true,
                    carryForward(request(List.of(record("SA-B-0001", "approved", "Ada", AT, null, "aaaaaaaaaaaa")), Map.of("Ada", owner), List.of())), null);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.records[0].classification").value("IMPORTED"))
                    .andExpect(jsonPath("$.records[0].matchedBy").value("REVIEW_DATE"))
                    .andExpect(jsonPath("$.records[0].carriedForward").value(true));
            reviews().listBaselineReviews(ref, sha, owner).andExpect(jsonPath("$[0].requirements[0].decision").value("APPROVED"));
        }

        @Test
        @DisplayName("Should keep a current Specmorrow decision and classify the newest record ALREADY_DECIDED")
        void specmorrowDecisionWins() throws Exception {
            // Arrange
            final String owner = subject();
            final String sha = repository();
            final String ref = connectedProject(owner);
            DecisionImportITestFixture.stubAccount(owner, "Ada", "Lovelace");
            reviews().recordRequirementDecision(ref, sha, owner, "{\"path\":\"specs/billing/spec.md\",\"requirement\":\"`SA-B-0001` Invoice\","
                    + "\"decision\":\"REJECTED\",\"reason\":\"Weekly is wrong\"}").andExpect(status().isOk());
            // Act
            final ResultActions response = reviews().importDecisions(ref, sha, subject(), true,
                    carryForward(request(List.of(record("SA-B-0001", "approved", "Ada", LATER, null, MONTHLY)), Map.of("Ada", owner), List.of())), null);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.records[0].classification").value("ALREADY_DECIDED"));
            reviews().listBaselineReviews(ref, sha, owner).andExpect(jsonPath("$[0].requirements[0].decision").value("REJECTED"));
        }
    }

    @Nested
    @DisplayName("importDecisions with carryForward after an earlier import")
    class CarryForwardEarlierImport {
        private static final String V1 = "## Requirements\n### Requirement: `SA-B-0001` Invoice\nThe system SHALL bill monthly.\n"
                + "### Requirement: `SA-B-0002` Refund\nThe system SHALL refund.\n";
        private static final String V2 = V1.replace("bill monthly", "bill weekly").replace("SHALL refund.", "SHALL refund in full.");
        private static final String INVOICE = "$[?(@.requirement == '`SA-B-0001` Invoice')]";

        private String repository() {
            GitHubITestFixture.stubRepository(Map.of("openspec/specs/billing/spec.md", V1));
            final String sha = GitHubITestFixture.remote().commit("refs/heads/main", Map.of("openspec/specs/billing/spec.md", V2), "2026-10-10T00:00:00Z");
            GitHubITestFixture.head(sha);
            return sha;
        }

        @Test
        @DisplayName("Should copy an earlier import on old text to the current text once, keep its event and thread, and leave current imports alone")
        void carriesEarlierImportForward() throws Exception {
            // Arrange
            final String owner = subject();
            final String sha = repository();
            final String ref = connectedProject(owner);
            DecisionImportITestFixture.stubAccount(owner, "Ada", "Lovelace");
            final String body = request(List.of(
                    record("SA-B-0001", "change_requested", "Ada", AT, "Name the billing day", DecisionImportITestFixture.hash("The system SHALL bill monthly.")),
                    record("SA-B-0002", "approved", "Ada", LATER, null, DecisionImportITestFixture.hash("The system SHALL refund in full."))),
                    Map.of("Ada", owner), List.of());
            reviews().importDecisions(ref, sha, subject(), true, body, null).andExpect(status().isOk());
            // Act
            final ResultActions preview = reviews().previewDecisionImport(ref, sha, subject(), true, carryForward(body));
            final ResultActions response = reviews().importDecisions(ref, sha, subject(), true, carryForward(body), null);
            final ResultActions again = reviews().importDecisions(ref, sha, subject(), true, carryForward(body), null);
            // Assert
            preview.andExpect(status().isOk())
                    .andExpect(jsonPath("$.records[0].classification").value("ALREADY_IMPORTED"))
                    .andExpect(jsonPath("$.records[0].carriedForward").value(true))
                    .andExpect(jsonPath("$.records[1].carriedForward").value(false));
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$.records[0].classification").value("IMPORTED"))
                    .andExpect(jsonPath("$.records[0].carriedForward").value(true))
                    .andExpect(jsonPath("$.records[1].classification").value("ALREADY_IMPORTED"));
            again.andExpect(status().isOk())
                    .andExpect(jsonPath("$.records[0].classification").value("ALREADY_IMPORTED"))
                    .andExpect(jsonPath("$.records[0].carriedForward").value(false));
            reviews().listBaselineReviews(ref, sha, owner)
                    .andExpect(jsonPath("$[0].requirements[0].decision").value("CHANGES_REQUESTED"))
                    .andExpect(jsonPath("$[0].requirements[0].carriedForward").value(true));
            reviews().listChangeDecisionHistory(ref, sha, owner, "specs/billing")
                    .andExpect(jsonPath(INVOICE, org.hamcrest.Matchers.hasSize(2)))
                    .andExpect(jsonPath(INVOICE + ".current", org.hamcrest.Matchers.containsInAnyOrder(true, false)));
            new CommentApiTestClient(mockMvc, ImportDecisionsTest.this::token).listChangeRequestThreads(ref, sha, owner, "specs/billing")
                    .andExpect(jsonPath("$", org.hamcrest.Matchers.hasSize(1)))
                    .andExpect(jsonPath("$[0].outdated").value(true));
        }

        @Test
        @DisplayName("Should leave an earlier import alone when a member decided the current text later")
        void specmorrowDecisionWins() throws Exception {
            // Arrange
            final String owner = subject();
            final String sha = repository();
            final String ref = connectedProject(owner);
            DecisionImportITestFixture.stubAccount(owner, "Ada", "Lovelace");
            final String body = request(List.of(record("SA-B-0001", "approved", "Ada", AT, null, DecisionImportITestFixture.hash("The system SHALL bill monthly."))),
                    Map.of("Ada", owner), List.of());
            reviews().importDecisions(ref, sha, subject(), true, body, null).andExpect(status().isOk());
            reviews().recordRequirementDecision(ref, sha, owner, "{\"path\":\"specs/billing/spec.md\",\"requirement\":\"`SA-B-0001` Invoice\","
                    + "\"decision\":\"REJECTED\",\"reason\":\"Weekly is wrong\"}").andExpect(status().isOk());
            // Act
            final ResultActions response = reviews().importDecisions(ref, sha, subject(), true, carryForward(body), null);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.records[0].classification").value("ALREADY_IMPORTED"))
                    .andExpect(jsonPath("$.records[0].carriedForward").value(false));
            reviews().listBaselineReviews(ref, sha, owner).andExpect(jsonPath("$[0].requirements[0].decision").value("REJECTED"));
        }
    }

    private ReviewApiTestClient reviews() {
        return new ReviewApiTestClient(mockMvc, this::token);
    }

    private String connectedProject(final String owner) throws Exception {
        when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
        final String ref = projects().createOwnedProject(owner);
        projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null).andExpect(status().isOk());
        return ref;
    }
}
