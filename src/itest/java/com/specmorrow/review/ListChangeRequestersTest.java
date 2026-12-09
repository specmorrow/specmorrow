package com.specmorrow.review;

import com.jayway.jsonpath.JsonPath;
import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.CommentApiTestClient;
import com.specmorrow.ReviewApiTestClient;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.openspec.GitHubITestFixture;
import com.specmorrow.project.ProjectITestFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

import static com.specmorrow.review.MentionITestFixture.stubPerson;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("ListChangeRequesters")
class ListChangeRequestersTest extends BaseIntegrationTest {
    private static final String SHA = ReviewITestFixture.SHA;

    @MockitoBean
    private GitHubInstallationTokenService tokens;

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

        @Test
        @DisplayName("Should read a change's requester from its linked change request, with the change request as source and no one as setter")
        void derivesFromTheLink() throws Exception {
            // Arrange
            final String owner = subject();
            final String bob = subject();
            final String ref = people(owner, bob);
            final String thread = request(ref, bob, bob, "First");
            linkProposal(ref, "demo", thread);
            // Act
            final ResultActions response = reviews().listChangeRequesters(ref, owner, false);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].change").value("demo"))
                    .andExpect(jsonPath("$[0].requester.subject").value(bob)).andExpect(jsonPath("$[0].changeRequest").value("CR-0001"))
                    .andExpect(jsonPath("$[0].setBy").doesNotExist()).andExpect(jsonPath("$[0].setAt").doesNotExist());
        }

        @Test
        @DisplayName("Should let an assigned requester win over the linked change request and fall back to it once cleared")
        void assignedWinsAndClearingFallsBack() throws Exception {
            // Arrange
            final String owner = subject();
            final String bob = subject();
            final String ada = subject();
            final String ref = people(owner, bob);
            projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(ada), true).andExpect(status().isOk());
            stubPerson(ada, "ada", true);
            linkProposal(ref, "demo", request(ref, bob, bob, "First"));
            // Act
            reviews().setChangeRequester(ref, owner, true, "demo", ada, null).andExpect(status().isOk());
            final ResultActions assigned = reviews().listChangeRequesters(ref, owner, false);
            final ResultActions cleared = reviews().setChangeRequester(ref, owner, true, "demo", null, null);
            // Assert
            assigned.andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].requester.subject").value(ada))
                    .andExpect(jsonPath("$[0].setBy.subject").value(owner)).andExpect(jsonPath("$[0].changeRequest").doesNotExist());
            cleared.andExpect(status().isOk()).andExpect(jsonPath("$.requester.subject").value(bob)).andExpect(jsonPath("$.changeRequest").value("CR-0001"));
            reviews().listChangeRequesters(ref, owner, false).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].requester.subject").value(bob)).andExpect(jsonPath("$[0].setBy").doesNotExist());
        }

        @Test
        @DisplayName("Should use the requester of the lowest-numbered linked change request")
        void usesTheOldestLinkedRequest() throws Exception {
            // Arrange
            final String owner = subject();
            final String bob = subject();
            final String ada = subject();
            final String ref = people(owner, bob);
            projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(ada), true).andExpect(status().isOk());
            stubPerson(ada, "ada", true);
            final String older = request(ref, bob, bob, "First");
            final String newer = request(ref, ada, ada, "Second");
            linkProposal(ref, "demo", newer);
            linkProposal(ref, "demo", older);
            // Act
            final ResultActions response = reviews().listChangeRequesters(ref, owner, false);
            // Assert
            response.andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].requester.subject").value(bob))
                    .andExpect(jsonPath("$[0].changeRequest").value("CR-0001"));
        }

        @Test
        @DisplayName("Should read the member a change request was recorded for, not who recorded it")
        void usesTheMemberRecordedFor() throws Exception {
            // Arrange
            final String owner = subject();
            final String bob = subject();
            final String ref = people(owner, bob);
            linkProposal(ref, "demo", request(ref, owner, bob, "First"));
            // Act
            final ResultActions response = reviews().listChangeRequesters(ref, owner, false);
            // Assert
            response.andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].requester.subject").value(bob));
        }

        @Test
        @DisplayName("Should list no requester for a change with neither an assignment nor a link")
        void listsNothingWithoutLinkOrAssignment() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = people(owner, subject());
            // Act
            final ResultActions response = reviews().listChangeRequesters(ref, owner, false);
            // Assert
            response.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        }
    }

    /** A GitHub-connected project owned by {@code owner} with {@code member} as a member. */
    private String people(final String owner, final String member) throws Exception {
        ReviewITestFixture.stubRepository(ReviewITestFixture.DELTA);
        when(tokens.token(org.mockito.ArgumentMatchers.eq("test-app"), org.mockito.ArgumentMatchers.eq(123L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("integration-token");
        stubPerson(owner, "otto", true);
        stubPerson(member, "bob", true);
        final String ref = projects().createOwnedProject(owner);
        projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null).andExpect(status().isOk());
        projects().addProjectMember(ref, owner, ProjectITestFixture.memberRequest(member), true).andExpect(status().isOk());
        return ref;
    }

    /** Records a change request on {@code requirement} of change demo, for {@code requester}, and returns its thread reference. */
    private String request(final String ref, final String recordedBy, final String requester, final String requirement) throws Exception {
        final String decision = ReviewITestFixture.decision(requirement, "CHANGES_REQUESTED");
        reviews().recordRequirementDecision(ref, SHA, recordedBy, recordedBy.equals(requester) ? decision : CommentITestFixture.withRequester(decision, requester),
                "cr-" + requirement + ref).andExpect(status().isOk());
        final String threads = new CommentApiTestClient(mockMvc, this::token).listChangeRequestThreads(ref, SHA, recordedBy, CommentITestFixture.CHANGE)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        final java.util.List<String> refs = JsonPath.read(threads, "$[?(@.requirement=='" + requirement + "')].ref");
        return refs.get(0);
    }

    private ReviewApiTestClient reviews() {
        return new ReviewApiTestClient(mockMvc, this::token);
    }
}
