package com.specmorrow.review;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.ReviewApiTestClient;
import com.specmorrow.project.ProjectITestFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static com.specmorrow.review.MentionITestFixture.stubPerson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(OutputCaptureExtension.class)
@DisplayName("API error logging")
class ApiErrorLoggingTest extends BaseIntegrationTest {

    @Nested
    @DisplayName("a failed API call")
    class FailedCall {
        @Test
        @DisplayName("Should log method, path and status at warn and keep the response unchanged when a client error is returned")
        void logsClientError(final CapturedOutput output) throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = project(owner, subject());
            stubPerson(owner, "otto", true);
            // Act
            reviews().setChangeRequester(ref, owner, true, "add-export", "subject-unknown", null).andExpect(status().isBadRequest());
            // Assert
            assertThat(output).contains("WARN").contains("PUT /api/projects/" + ref + "/change-requesters -> 400: ");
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
