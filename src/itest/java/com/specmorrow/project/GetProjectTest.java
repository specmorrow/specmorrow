package com.specmorrow.project;

import com.specmorrow.BaseIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("GetProject")
class GetProjectTest extends BaseIntegrationTest {
    @Nested
    @DisplayName("getProject")
    class Get {
        @Test
        @DisplayName("Should let an unassigned administrator read and manage a project without being a member")
        void letsUnassignedAdministratorReadProject() throws Exception {
            // Arrange
            final String ref = projects().createOwnedProject(subject());

            // Act
            final ResultActions project = projects().getProject(ref, subject(), true);

            // Assert
            project.andExpect(status().isOk())
                    .andExpect(jsonPath("$.internalRef").value(ref))
                    .andExpect(jsonPath("$.canManage").value(true))
                    .andExpect(jsonPath("$.member").value(false));
        }

        @Test
        @DisplayName("Should report membership without management for the owner without the administrator role")
        void reportsOwnerMembership() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);

            // Act
            final ResultActions project = projects().getProject(ref, owner, false);

            // Assert
            project.andExpect(status().isOk())
                    .andExpect(jsonPath("$.canManage").value(false))
                    .andExpect(jsonPath("$.member").value(true));
        }

        @Test
        @DisplayName("Should hide a project from a non-administrator outside it")
        void hidesProjectFromOutsider() throws Exception {
            // Arrange
            final String ref = projects().createOwnedProject(subject());

            // Act
            final ResultActions project = projects().getProject(ref, subject(), false);

            // Assert
            project.andExpect(status().isNotFound());
        }
    }
}
