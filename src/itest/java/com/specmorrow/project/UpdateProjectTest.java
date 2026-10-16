package com.specmorrow.project;

import com.specmorrow.BaseIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("UpdateProject")
class UpdateProjectTest extends BaseIntegrationTest {
    @Nested
    @DisplayName("updateProject")
    class UpdateProject {
        @Test
        @DisplayName("Should let an unassigned administrator rename a project without changing its reference")
        void letsUnassignedAdministratorRenameProject() throws Exception {
            // Arrange
            final String ref =
                    projects()
                            .createOwnedProject(
                                    subject(), ProjectITestFixture.projectRequest("Original"));

            // Act
            final ResultActions response =
                    projects()
                            .updateProject(
                                    ref,
                                    ProjectITestFixture.updateProjectRequest("Renamed project"),
                                    subject(),
                                    true);

            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$.internalRef").value(ref))
                    .andExpect(jsonPath("$.name").value("Renamed project"))
                    .andExpect(jsonPath("$.canManage").value(true))
                    .andExpect(jsonPath("$.member").value(false));
        }

        @Test
        @DisplayName("Should deny the owner without the administrator role")
        void deniesOwnerWithoutAdministratorRole() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref =
                    projects()
                            .createOwnedProject(
                                    owner, ProjectITestFixture.projectRequest("Original"));

            // Act
            final ResultActions denied =
                    projects()
                            .updateProject(
                                    ref,
                                    ProjectITestFixture.updateProjectRequest("Should not save"),
                                    owner,
                                    false);
            final ResultActions unchanged = projects().getProject(ref, owner, false);

            // Assert
            denied.andExpect(status().isForbidden());
            unchanged.andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Original"));
        }

        @Test
        @DisplayName("Should deny a project member without management permission")
        void deniesRegularMember() throws Exception {
            // Arrange
            final String owner = subject();
            final String member = subject();
            final String ref =
                    projects()
                            .createOwnedProject(
                                    owner, ProjectITestFixture.projectRequest("Original"));
            projects()
                    .addProjectMember(ref, owner, ProjectITestFixture.memberRequest(member), true)
                    .andExpect(status().isOk());

            // Act
            final ResultActions denied =
                    projects()
                            .updateProject(
                                    ref,
                                    ProjectITestFixture.updateProjectRequest("Should not save"),
                                    member,
                                    false);
            final ResultActions unchanged = projects().getProject(ref, owner, false);

            // Assert
            denied.andExpect(status().isForbidden());
            unchanged.andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Original"));
        }

        @Test
        @DisplayName("Should hide a project from a caller without access")
        void hidesProjectFromOutsider() throws Exception {
            // Arrange
            final String ref = projects().createOwnedProject(subject());

            // Act
            final ResultActions response =
                    projects()
                            .updateProject(
                                    ref,
                                    ProjectITestFixture.updateProjectRequest("Hidden"),
                                    subject(),
                                    false);

            // Assert
            response.andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Should reject a blank name and leave the project unchanged")
        void rejectsBlankName() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref =
                    projects()
                            .createOwnedProject(
                                    owner, ProjectITestFixture.projectRequest("Original"));

            // Act
            final ResultActions rejected =
                    projects()
                            .updateProject(
                                    ref,
                                    ProjectITestFixture.blankProjectNameRequest(),
                                    owner,
                                    true);
            final ResultActions unchanged = projects().getProject(ref, owner, false);

            // Assert
            rejected.andExpect(status().isBadRequest());
            unchanged.andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Original"));
        }
    }
}
