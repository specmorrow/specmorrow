package com.specmorrow.project;

import com.jayway.jsonpath.JsonPath;
import com.specmorrow.BaseIntegrationTest;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("CreateProject")
@RequiredArgsConstructor
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class CreateProjectTest extends BaseIntegrationTest {
    private final JdbcTemplate jdbcTemplate;

    @Nested
    @DisplayName("createProject")
    class Create {
        @Test
        @DisplayName("Should create a project with its owner as the initial member")
        void createsProjectWithOwnerMembership() throws Exception {
            // Arrange
            final String owner = subject();

            // Act
            final ResultActions created =
                    projects()
                            .createProject(ProjectITestFixture.uniqueProjectRequest(), owner, true);
            final String ref =
                    JsonPath.read(
                            created.andReturn().getResponse().getContentAsString(),
                            "$.internalRef");
            final ResultActions members = projects().listProjectMembers(ref, owner);
            final ResultActions projects = projects().listProjects(owner);

            // Assert
            created.andExpect(status().isCreated());
            members.andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].subject").value(owner));
            projects.andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].internalRef").value(hasItem(ref)));
        }

        @Test
        @DisplayName("Should stamp the authenticated subject as creator and modifier when a project is created")
        void stampsCreator() throws Exception {
            // Arrange
            final String owner = subject();

            // Act
            final String ref =
                    projects().createOwnedProject(owner);

            // Assert
            assertThat(
                            jdbcTemplate.queryForObject(
                                    "select created_by || '|' || modified_by || '|' || (modified_at is not null)"
                                            + " from project where internal_ref = ?",
                                    String.class,
                                    ref))
                    .isEqualTo(owner + "|" + owner + "|true");
            assertThat(
                            jdbcTemplate.queryForList(
                                    "select m.created_by from project_member m join project p on p.id = m.project_id"
                                            + " where p.internal_ref = ?",
                                    String.class,
                                    ref))
                    .containsExactly(owner);
        }
    }
}
