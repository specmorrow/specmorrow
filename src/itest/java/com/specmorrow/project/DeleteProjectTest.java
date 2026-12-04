package com.specmorrow.project;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.CommentApiTestClient;
import com.specmorrow.ReviewApiTestClient;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.openspec.GitHubITestFixture;
import com.specmorrow.review.CommentITestFixture;
import com.specmorrow.review.ReviewITestFixture;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

import static com.specmorrow.review.MentionITestFixture.mention;
import static com.specmorrow.review.MentionITestFixture.stubPerson;
import static com.specmorrow.review.MentionITestFixture.withMentions;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("DeleteProject")
@RequiredArgsConstructor
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class DeleteProjectTest extends BaseIntegrationTest {
    private static final String SHA = ReviewITestFixture.SHA;
    private static final String[] PROJECT_TABLES = {
        "project_member", "github_repository_binding", "requirement_decision", "change_request_thread", "change_requester"
    };

    private final JdbcTemplate jdbcTemplate;

    @MockitoBean
    private GitHubInstallationTokenService tokens;

    @Nested
    @DisplayName("deleteProject")
    class Delete {
        @Test
        @DisplayName("Should let an unassigned administrator remove a project so nobody can list or read it")
        void removesProject() throws Exception {
            // Arrange
            final String owner = subject();
            final String administrator = subject();
            final String ref = projects().createOwnedProject(owner);

            // Act
            final ResultActions removal = projects().deleteProject(ref, administrator, true);

            // Assert
            removal.andExpect(status().isNoContent());
            projects().getProject(ref, owner, false).andExpect(status().isNotFound());
            projects().getProject(ref, administrator, true).andExpect(status().isNotFound());
            projects().listProjects(owner).andExpect(jsonPath("$[*].internalRef", not(hasItem(ref))));
            projects().listProjects(administrator, true).andExpect(jsonPath("$[*].internalRef", not(hasItem(ref))));
            assertThat(jdbcTemplate.queryForObject(
                    "select count(*) from project where internal_ref = ? and deleted_at < '9999-01-01'", Long.class, ref)).isOne();
        }

        @Test
        @DisplayName("Should deny the owner without the role, hide the project from outsiders and reject anonymous callers")
        void enforcesPermissions() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);

            // Act
            final ResultActions ownerWithoutRole = projects().deleteProject(ref, owner, false);
            final ResultActions outsider = projects().deleteProject(ref, subject(), false);
            final ResultActions anonymous = projects().deleteProjectWithoutAuthentication(ref);

            // Assert
            ownerWithoutRole.andExpect(status().isForbidden());
            outsider.andExpect(status().isNotFound());
            anonymous.andExpect(status().isUnauthorized());
            projects().getProject(ref, owner, false).andExpect(status().isOk());
        }

        @Test
        @DisplayName("Should return not found when the project is already removed")
        void rejectsRepeatedRemoval() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            projects().deleteProject(ref, owner, true).andExpect(status().isNoContent());

            // Act
            final ResultActions repeated = projects().deleteProject(ref, owner, true);

            // Assert
            repeated.andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Should remove the specs, reviews, threads, mentions and members of the project and keep their rows")
        void removesLinkedData() throws Exception {
            // Arrange
            final String owner = subject();
            final String ada = subject();
            stubPerson(owner, "otto", true);
            stubPerson(ada, "ada", true);
            final String ref = connectedProject(owner, ada);
            final String other = connectedProject(owner, ada);
            reviews().setChangeRequester(ref, owner, true, "demo", ada, null).andExpect(status().isOk());
            reviews().recordRequirementDecision(ref, SHA, owner, withMentions(
                    ReviewITestFixture.decision("First", "CHANGES_REQUESTED", "Fix @ada"), mention(ada, 4, 8)), "dp-" + ref)
                    .andExpect(status().isOk());
            reviews().recordRequirementDecision(other, SHA, owner, withMentions(
                    ReviewITestFixture.decision("First", "CHANGES_REQUESTED", "Fix @ada"), mention(ada, 4, 8)), "dp-" + other)
                    .andExpect(status().isOk());
            final long projectId = jdbcTemplate.queryForObject("select id from project where internal_ref = ?", Long.class, ref);

            // Act
            final ResultActions removal = projects().deleteProject(ref, owner, true);

            // Assert
            removal.andExpect(status().isNoContent());
            openSpecs().listOpenSpecSnapshots(ref, ada).andExpect(status().isNotFound());
            reviews().listChangeReviews(ref, SHA, ada).andExpect(status().isNotFound());
            reviews().listBaselineReviews(ref, SHA, ada).andExpect(status().isNotFound());
            comments().listChangeRequestThreads(ref, SHA, ada, CommentITestFixture.CHANGE).andExpect(status().isNotFound());
            reviews().listChangeRequesters(ref, owner, true).andExpect(status().isNotFound());
            reviews().listMyReviewMentions(ada, true, null, null).andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].projectRef").value(other));
            for (final String table : PROJECT_TABLES) {
                assertThat(activeRows(table, projectId)).as(table).isZero();
                assertThat(allRows(table, projectId)).as(table).isPositive();
            }
            assertThat(jdbcTemplate.queryForObject("""
                    select count(*) from review_mention mention join change_request_message message on mention.message_id = message.id
                    join change_request_thread thread on message.thread_id = thread.id
                    where thread.project_id = ? and (mention.deleted_at > now() or message.deleted_at > now())""", Long.class, projectId))
                    .isZero();
        }
    }

    private long activeRows(final String table, final long projectId) {
        return jdbcTemplate.queryForObject("select count(*) from " + table + " where project_id = ? and deleted_at > now()", Long.class, projectId);
    }

    private long allRows(final String table, final long projectId) {
        return jdbcTemplate.queryForObject("select count(*) from " + table + " where project_id = ?", Long.class, projectId);
    }

    private String connectedProject(final String owner, final String member) throws Exception {
        ReviewITestFixture.stubRepository(ReviewITestFixture.DELTA);
        when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
        final String ref = projects().createOwnedProject(owner);
        projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null).andExpect(status().isOk());
        projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(member), true).andExpect(status().isOk());
        return ref;
    }

    private ReviewApiTestClient reviews() {
        return new ReviewApiTestClient(mockMvc, this::token);
    }

    private CommentApiTestClient comments() {
        return new CommentApiTestClient(mockMvc, this::token);
    }
}
