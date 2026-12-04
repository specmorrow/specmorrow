package com.specmorrow.project;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.dto.CreateProjectRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("CreateProjectValidation")
class CreateProjectValidationTest extends BaseIntegrationTest {
    @Nested
    @DisplayName("createProject")
    class Create {
        @Test
        @DisplayName(
                "Should deny creation to non-administrators and reject unauthenticated or"
                        + " blank-name requests")
        void validatesProjectCreationAccessAndName() throws Exception {
            // Arrange
            final CreateProjectRequest validRequest = ProjectITestFixture.uniqueProjectRequest();
            final CreateProjectRequest invalidRequest = ProjectITestFixture.blankNameRequest();

            // Act
            final ResultActions nonAdmin = projects().createProject(validRequest, subject(), false);
            final ResultActions unauthenticated =
                    projects().createProjectWithoutAuthentication(invalidRequest);
            final ResultActions blankName =
                    projects().createProject(invalidRequest, subject(), true);

            // Assert
            nonAdmin.andExpect(status().isForbidden());
            unauthenticated.andExpect(status().isUnauthorized());
            blankName.andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Should render schema validation failures as standard problem errors")
        void rendersSchemaValidationErrors() throws Exception {
            // Arrange
            final CreateProjectRequest request = ProjectITestFixture.projectRequest(null);

            // Act
            final ResultActions response = projects().createProject(request, subject(), true);

            // Assert
            response.andExpect(status().isBadRequest())
                    .andExpect(
                            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.errors", hasSize(1)))
                    .andExpect(content().string(not(containsString("name"))));
        }
    }
}
