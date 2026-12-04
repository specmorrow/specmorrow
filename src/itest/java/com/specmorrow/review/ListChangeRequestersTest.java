package com.specmorrow.review;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.ReviewApiTestClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static com.specmorrow.review.MentionITestFixture.stubPerson;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("ListChangeRequesters")
class ListChangeRequestersTest extends BaseIntegrationTest {

    @Nested
    @DisplayName("listChangeRequesters")
    class ListRequesters {
        @Test
        @DisplayName("Should list assigned requesters by change name to anyone who can read the project")
        void listsRequesters() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);
            stubPerson(owner, "otto", true);
            reviews().setChangeRequester(ref, owner, true, "zeta", owner, null).andExpect(status().isOk());
            reviews().setChangeRequester(ref, owner, true, "alpha", owner, null).andExpect(status().isOk());
            // Act
            final ResultActions response = reviews().listChangeRequesters(ref, owner, false);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[0].change").value("alpha")).andExpect(jsonPath("$[1].change").value("zeta"))
                    .andExpect(jsonPath("$[0].requester.displayName").value("Name otto"));
            reviews().listChangeRequesters(ref, subject(), true).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
            reviews().listChangeRequesters(ref, subject(), false).andExpect(status().isNotFound());
            reviews().listChangeRequesters(ref, null, false).andExpect(status().isUnauthorized());
        }
    }

    private ReviewApiTestClient reviews() {
        return new ReviewApiTestClient(mockMvc, this::token);
    }
}
