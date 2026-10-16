package com.specmorrow.project;

import com.specmorrow.BaseIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("ListProjects")
class ListProjectsTest extends BaseIntegrationTest {
    @Nested
    @DisplayName("listProjects")
    class ListProjects {
        @Test
        @DisplayName("Should return projects owned by the authenticated user")
        void returnsOwnedProjects() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);

            // Act
            final ResultActions response = projects().listProjects(owner);

            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].internalRef").value(ref));
        }

        @Test
        @DisplayName("Should return no unrelated projects to an outsider")
        void filtersProjectListForOutsider() throws Exception {
            // Arrange
            projects().createOwnedProject(subject());

            // Act
            final ResultActions response = projects().listProjects(subject());

            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        }

        @Test
        @DisplayName("Should return every project to an administrator, flagging membership")
        void returnsEveryProjectToAdministrator() throws Exception {
            // Arrange
            final String administrator = subject();
            final String joined = projects().createOwnedProject(administrator);
            final String other = projects().createOwnedProject(subject());

            // Act
            final ResultActions response = projects().listProjects(administrator, true);

            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.internalRef == '" + joined + "')].member").value(true))
                    .andExpect(jsonPath("$[?(@.internalRef == '" + other + "')].member").value(false))
                    .andExpect(jsonPath("$[?(@.internalRef == '" + other + "')].canManage").value(true));
        }
    }
}
