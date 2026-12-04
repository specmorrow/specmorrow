package com.specmorrow.openspec;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("GetOpenSpecPriorSpecs")
class GetOpenSpecPriorSpecsTest extends BaseIntegrationTest {
    @MockitoBean
    GitHubInstallationTokenService tokens;

    private String connectedProject(final String owner) throws Exception {
        PriorSpecITestFixture.stubRepository();
        when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
        final String ref = projects().createOwnedProject(owner);
        projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null).andExpect(status().isOk());
        return ref;
    }

    @Nested
    @DisplayName("getOpenSpecPriorSpecs")
    class Get {
        @Test
        @DisplayName("Should return the baseline spec saved at the parent of the archive commit")
        void returnsSavedPriorBaseline() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);

            // Act
            final ResultActions response = openSpecs().getOpenSpecPriorSpecs(
                    ref, PriorSpecITestFixture.SHA, PriorSpecITestFixture.ARCHIVE, owner, false);

            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].path").value("specs/project/spec.md"))
                    .andExpect(jsonPath("$[0].available").value(true))
                    .andExpect(jsonPath("$[0].content").value(PriorSpecITestFixture.BEFORE))
                    .andExpect(jsonPath("$[0].sourceCommitSha").value(PriorSpecITestFixture.PARENT));
        }

        @Test
        @DisplayName("Should report a prior baseline as unavailable when the archive folder has no history")
        void reportsUnavailableHistory() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);

            // Act
            final ResultActions response = openSpecs().getOpenSpecPriorSpecs(
                    ref, PriorSpecITestFixture.SHA, PriorSpecITestFixture.NO_HISTORY, owner, false);

            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].available").value(false))
                    .andExpect(jsonPath("$[0].content").doesNotExist());
        }

        @Test
        @DisplayName("Should hide prior baselines from outsiders and show them to administrators")
        void enforcesProjectAccess() throws Exception {
            // Arrange
            final String ref = connectedProject(subject());

            // Act
            final ResultActions outsider = openSpecs().getOpenSpecPriorSpecs(
                    ref, PriorSpecITestFixture.SHA, PriorSpecITestFixture.ARCHIVE, subject(), false);
            final ResultActions administrator = openSpecs().getOpenSpecPriorSpecs(
                    ref, PriorSpecITestFixture.SHA, PriorSpecITestFixture.ARCHIVE, subject(), true);

            // Assert
            outsider.andExpect(status().isNotFound());
            administrator.andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
        }

        @Test
        @DisplayName("Should return an empty list for an archive without saved prior baselines")
        void returnsEmptyForUnknownArchive() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);

            // Act
            final ResultActions response = openSpecs().getOpenSpecPriorSpecs(
                    ref, PriorSpecITestFixture.SHA, "2026-01-01-unknown", owner, false);

            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        }

        @Test
        @DisplayName("Should reject an invalid archive name")
        void rejectsInvalidArchiveName() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = connectedProject(owner);

            // Act
            final ResultActions response = openSpecs().getOpenSpecPriorSpecs(
                    ref, PriorSpecITestFixture.SHA, "bad name!", owner, false);

            // Assert
            response.andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors").isArray());
        }
    }
}
