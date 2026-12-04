package com.specmorrow.review;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.CommentApiTestClient;
import com.specmorrow.project.ProjectITestFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.notFound;
import static com.github.tomakehurst.wiremock.client.WireMock.serverError;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.specmorrow.review.MentionITestFixture.stubPerson;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("SearchProjectMentionRecipients")
class SearchProjectMentionRecipientsTest extends BaseIntegrationTest {

    @Nested
    @DisplayName("searchProjectMentionRecipients")
    class Search {
        @Test
        @DisplayName("Should return matching enabled members including the owner in username order without emails or roles")
        void findsTeammates() throws Exception {
            // Arrange
            final String owner = subject();
            final String member = subject();
            final String ref = project(owner, member);
            stubPerson(owner, "adam", true);
            stubPerson(member, "ada", true);
            // Act
            final ResultActions response = comments().searchProjectMentionRecipients(ref, member, false, "AD");
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.hasMore").value(false))
                    .andExpect(jsonPath("$.recipients.length()").value(2))
                    .andExpect(jsonPath("$.recipients[0].username").value("ada")).andExpect(jsonPath("$.recipients[0].subject").value(member))
                    .andExpect(jsonPath("$.recipients[0].displayName").value("Name ada"))
                    .andExpect(jsonPath("$.recipients[1].username").value("adam"))
                    .andExpect(jsonPath("$.recipients[0].email").doesNotExist()).andExpect(jsonPath("$.recipients[0].roles").doesNotExist());
        }

        @Test
        @DisplayName("Should match a teammate on the start of their first name as well as their username")
        void findsTeammatesByFirstName() throws Exception {
            // Arrange
            final String owner = subject();
            final String member = subject();
            final String ref = project(owner, member);
            stubPerson(owner, "ghopper", "Grace", "Hopper", true);
            stubPerson(member, "alovelace", "Ada", "Lovelace", true);
            // Act / Assert
            comments().searchProjectMentionRecipients(ref, owner, false, "ADA").andExpect(status().isOk())
                    .andExpect(jsonPath("$.recipients.length()").value(1)).andExpect(jsonPath("$.recipients[0].username").value("alovelace"))
                    .andExpect(jsonPath("$.recipients[0].displayName").value("Ada Lovelace"));
            comments().searchProjectMentionRecipients(ref, owner, false, "gh").andExpect(jsonPath("$.recipients[0].username").value("ghopper"));
            comments().searchProjectMentionRecipients(ref, owner, false, "lovelace").andExpect(jsonPath("$.recipients.length()").value(0));
        }

        @Test
        @DisplayName("Should leave out disabled, unknown and non-member accounts and report more matches beyond twenty")
        void boundsResults() throws Exception {
            // Arrange
            final String owner = subject();
            final String disabled = subject();
            final String unknown = subject();
            final String ref = project(owner, disabled);
            projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(unknown), true).andExpect(status().isOk());
            stubPerson(owner, "owner", true);
            stubPerson(disabled, "olive", false);
            stubFor(get(urlPathEqualTo("/admin/realms/specmorrow/users/" + unknown)).willReturn(notFound()));
            stubPerson(subject(), "oscar", true);
            for (int index = 0; index < 20; index++) {
                final String extra = subject();
                projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(extra), true).andExpect(status().isOk());
                stubPerson(extra, "oz" + (char) ('a' + index), true);
            }
            // Act / Assert
            comments().searchProjectMentionRecipients(ref, owner, false, "ol").andExpect(status().isOk())
                    .andExpect(jsonPath("$.recipients.length()").value(0)).andExpect(jsonPath("$.hasMore").value(false));
            comments().searchProjectMentionRecipients(ref, owner, false, "os").andExpect(jsonPath("$.recipients.length()").value(0));
            comments().searchProjectMentionRecipients(ref, owner, false, "o").andExpect(status().isOk())
                    .andExpect(jsonPath("$.recipients.length()").value(20)).andExpect(jsonPath("$.hasMore").value(true));
            comments().searchProjectMentionRecipients(ref, owner, false, "ow").andExpect(jsonPath("$.recipients.length()").value(1))
                    .andExpect(jsonPath("$.hasMore").value(false));
        }

        @Test
        @DisplayName("Should give non-members, unjoined administrators and unknown projects the same 404 and deny anonymous callers")
        void refusesOutsiders() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = project(owner, null);
            stubPerson(owner, "owner", true);
            // Act / Assert
            comments().searchProjectMentionRecipients(ref, subject(), false, "o").andExpect(status().isNotFound());
            comments().searchProjectMentionRecipients(ref, subject(), true, "o").andExpect(status().isNotFound());
            comments().searchProjectMentionRecipients("missing-project", owner, false, "o").andExpect(status().isNotFound());
            comments().searchProjectMentionRecipients(ref, null, false, "o").andExpect(status().isUnauthorized());
            comments().searchProjectMentionRecipients(ref, owner, false, "").andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Should report a retryable error instead of an empty result when accounts cannot be read")
        void reportsUnavailableAccounts() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = project(owner, null);
            stubPerson(owner, "owner", true);
            stubFor(get(urlPathEqualTo("/admin/realms/specmorrow/users/" + owner)).willReturn(serverError()));
            // Act / Assert
            comments().searchProjectMentionRecipients(ref, owner, false, "o").andExpect(status().isServiceUnavailable());
        }
    }

    private CommentApiTestClient comments() {
        return new CommentApiTestClient(mockMvc, this::token);
    }

    private String project(final String owner, final String member) throws Exception {
        final String ref = projects().createOwnedProject(owner);
        if (member != null) {
            projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(member), true).andExpect(status().isOk());
        }
        return ref;
    }
}
