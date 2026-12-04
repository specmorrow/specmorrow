package com.specmorrow.openspec;

import com.specmorrow.BaseIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("ListGitHubApps")
class ListGitHubAppsTest extends BaseIntegrationTest {
    @Nested
    @DisplayName("listGitHubApps")
    class ListApps {
        @Test
        @DisplayName("Should return configured App IDs when the caller is a project member")
        void listsConfiguredApps() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            // Act
            final ResultActions response = projects().listGitHubApps(ref, owner);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$[0]").value("test-app"));
        }
    }
}
