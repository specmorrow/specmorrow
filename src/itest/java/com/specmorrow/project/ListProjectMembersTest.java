package com.specmorrow.project;

import com.specmorrow.BaseIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("ListProjectMembers")
class ListProjectMembersTest extends BaseIntegrationTest {
    @Nested
    @DisplayName("listProjectMembers")
    class ListProjectMembers {
        @Test
        @DisplayName("Should return the owner as the initial project member")
        void returnsInitialOwner() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);

            // Act
            final ResultActions response = projects().listProjectMembers(ref, owner);

            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].subject").value(owner))
                    .andExpect(jsonPath("$[0].owner").value(true));
        }
    }
}
