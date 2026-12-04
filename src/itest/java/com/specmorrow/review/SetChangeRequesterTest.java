package com.specmorrow.review;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.ReviewApiTestClient;
import com.specmorrow.project.ProjectITestFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static com.specmorrow.review.MentionITestFixture.stubPerson;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("SetChangeRequester")
class SetChangeRequesterTest extends BaseIntegrationTest {

    @Nested
    @DisplayName("setChangeRequester")
    class SetRequester {
        @Test
        @DisplayName("Should let administrators assign, replace and clear a change's requester and record who set it")
        void assignsRequester() throws Exception {
            // Arrange
            final String owner = subject();
            final String grace = subject();
            final String ref = project(owner, grace);
            stubPerson(owner, "otto", true);
            stubPerson(grace, "grace", true);
            // Act
            final ResultActions assigned = reviews().setChangeRequester(ref, owner, true, "add-export", grace, null);
            // Assert
            assigned.andExpect(status().isOk()).andExpect(jsonPath("$.change").value("add-export"))
                    .andExpect(jsonPath("$.requester.subject").value(grace)).andExpect(jsonPath("$.requester.displayName").value("Name grace"))
                    .andExpect(jsonPath("$.setBy.subject").value(owner)).andExpect(jsonPath("$.setAt").isString());
            reviews().setChangeRequester(ref, grace, true, "add-export", owner, null).andExpect(status().isOk())
                    .andExpect(jsonPath("$.requester.subject").value(owner)).andExpect(jsonPath("$.setBy.subject").value(grace));
            reviews().listChangeRequesters(ref, owner, false).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].requester.subject").value(owner));
            reviews().setChangeRequester(ref, owner, true, "add-export", null, null).andExpect(status().isOk())
                    .andExpect(jsonPath("$.requester").doesNotExist());
            reviews().listChangeRequesters(ref, owner, false).andExpect(jsonPath("$.length()").value(0));
        }

        @Test
        @DisplayName("Should refuse invalid requesters, change names and non-administrators without storing anything")
        void refusesInvalid() throws Exception {
            // Arrange
            final String owner = subject();
            final String disabled = subject();
            final String outsider = subject();
            final String ref = project(owner, disabled);
            stubPerson(owner, "otto", true);
            stubPerson(disabled, "dora", false);
            stubPerson(outsider, "olga", true);
            final String key = "requester-" + ref;
            // Act / Assert
            for (final String requester : new String[] {disabled, outsider, "subject-unknown"}) {
                reviews().setChangeRequester(ref, owner, true, "add-export", requester, key).andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.errors[0]").value("The requester is not a member of this project"));
            }
            for (final String change : new String[] {"archive", "../x", "a b", ".hidden"}) {
                reviews().setChangeRequester(ref, owner, true, change, owner, null).andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.errors[0]").value("The change name is not a change folder name"));
            }
            reviews().setChangeRequester(ref, owner, false, "add-export", owner, null).andExpect(status().isForbidden());
            reviews().setChangeRequester(ref, outsider, false, "add-export", owner, null).andExpect(status().isNotFound());
            reviews().setChangeRequester(ref, null, false, "add-export", owner, null).andExpect(status().isUnauthorized());
            reviews().listChangeRequesters(ref, owner, false).andExpect(jsonPath("$.length()").value(0));
            reviews().setChangeRequester(ref, owner, true, "add-export", owner, key).andExpect(status().isOk());
            reviews().setChangeRequester(ref, subject(), true, "add-export", null, null).andExpect(status().isOk())
                    .andExpect(jsonPath("$.requester").doesNotExist());
        }

        @Test
        @DisplayName("Should replay a retry without another history entry and refuse the key for other content")
        void replaysRetry() throws Exception {
            // Arrange
            final String owner = subject();
            final String grace = subject();
            final String ref = project(owner, grace);
            stubPerson(owner, "otto", true);
            stubPerson(grace, "grace", true);
            final String key = "replay-" + ref;
            reviews().setChangeRequester(ref, owner, true, "add-export", grace, key).andExpect(status().isOk());
            projects().removeProjectMember(ref, owner, grace, true).andExpect(status().isNoContent());
            // Act
            final ResultActions retry = reviews().setChangeRequester(ref, owner, true, "add-export", grace, key);
            // Assert
            retry.andExpect(status().isOk()).andExpect(jsonPath("$.requester.subject").value(grace));
            reviews().setChangeRequester(ref, owner, true, "add-export", owner, key).andExpect(status().isConflict());
            reviews().setChangeRequester(ref, owner, true, "add-export", null, key).andExpect(status().isConflict());
            reviews().listChangeRequesters(ref, owner, false).andExpect(jsonPath("$[0].requester.subject").value(grace));
        }
    }

    private ReviewApiTestClient reviews() {
        return new ReviewApiTestClient(mockMvc, this::token);
    }

    private String project(final String owner, final String member) throws Exception {
        final String ref = projects().createOwnedProject(owner);
        projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(member), true).andExpect(status().isOk());
        return ref;
    }
}
