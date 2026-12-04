package com.specmorrow.openspec;

import com.specmorrow.BaseIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("ListOpenSpecChangePullRequests")
class ListOpenSpecChangePullRequestsTest extends BaseIntegrationTest {
    @Nested
    @DisplayName("listOpenSpecChangePullRequests")
    class ListSaved {
        @Test
        @DisplayName("Should report unavailable rather than an invented synchronized empty collection")
        void noCollection() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            // Act
            final ResultActions result = openSpecs().listOpenSpecChangePullRequests(ref, owner, false);
            // Assert
            result.andExpect(status().isOk()).andExpect(jsonPath("$.available").value(false))
                    .andExpect(jsonPath("$.pullRequests.length()").value(0));
            openSpecs().listOpenSpecChangePullRequests(ref, subject(), false).andExpect(status().isNotFound());
            openSpecs().listOpenSpecChangePullRequests(ref, subject(), false, true).andExpect(status().isOk())
                    .andExpect(jsonPath("$.available").value(false));
        }

        private ResultActions unauthenticatedRead(final String ref) throws Exception {
            return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/projects/{ref}/openspec/pull-requests", ref));
        }

        private ResultActions unauthenticatedSync(final String ref) throws Exception {
            return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/projects/{ref}/openspec/pull-requests/sync", ref));
        }

        @Test
        @DisplayName("Should reject unauthenticated reads and synchronization")
        void requiresAuthentication() throws Exception {
            // Arrange
            final String ref = projects().createOwnedProject(subject());
            // Act
            final ResultActions response = unauthenticatedRead(ref);
            // Assert
            response.andExpect(status().isUnauthorized());
            unauthenticatedSync(ref).andExpect(status().isUnauthorized());
        }

        private ResultActions invalidFilter(final String ref, final String owner) throws Exception {
            return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/projects/{ref}/openspec/pull-requests", ref)
                    .with(token(owner, false)).param("pullRequest", "-1").param("headSha", "invalid").param("sourceRepository", "0"));
        }

        @Test
        @DisplayName("Should report typed filter validation as problem errors")
        void validatesTypedFilter() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            // Act
            final ResultActions response = invalidFilter(ref, owner);
            // Assert
            response.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors").isArray());
        }
    }
}
