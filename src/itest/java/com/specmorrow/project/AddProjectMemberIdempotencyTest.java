package com.specmorrow.project;

import java.util.UUID;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.dto.AddProjectMemberRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("AddProjectMemberIdempotency")
class AddProjectMemberIdempotencyTest extends BaseIntegrationTest {
    @Nested
    @DisplayName("addProjectMember")
    class Add {
        @Test
        @DisplayName("Should replay member addition and keep project outcomes scoped")
        void replaysMemberAdditionWithinItsProject() throws Exception {
            // Arrange
            final String owner = subject();
            final String otherOwner = subject();
            final String member = subject();
            final String ref = projects().createOwnedProject(owner);
            final String otherRef = projects().createOwnedProject(otherOwner);
            final String key = UUID.randomUUID().toString();
            final AddProjectMemberRequest request = ProjectITestFixture.memberRequest(member);

            // Act
            final ResultActions first =
                    projects().addProjectMember(ref, owner, request, true, key);
            final ResultActions replay =
                    projects().addProjectMember(ref, owner, request, true, key);
            final ResultActions changed =
                    projects()
                            .addProjectMember(
                                    ref,
                                    owner,
                                    ProjectITestFixture.memberRequest(subject()),
                                    true,
                                    key);
            final ResultActions otherProject =
                    projects().addProjectMember(otherRef, otherOwner, request, true, key);
            final ResultActions members = projects().listProjectMembers(ref, owner);

            // Assert
            first.andExpect(status().isOk());
            replay.andExpect(status().isOk()).andExpect(jsonPath("$.subject").value(member));
            changed.andExpect(status().isConflict());
            otherProject.andExpect(status().isNotFound());
            members.andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
        }
    }
}
