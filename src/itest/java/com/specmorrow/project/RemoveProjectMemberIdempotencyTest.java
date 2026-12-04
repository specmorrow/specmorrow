package com.specmorrow.project;

import java.util.UUID;

import com.specmorrow.BaseIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("RemoveProjectMemberIdempotency")
class RemoveProjectMemberIdempotencyTest extends BaseIntegrationTest {
    @Nested
    @DisplayName("removeProjectMember")
    class Remove {
        @Test
        @DisplayName("Should replay member removal without removing a later re-added membership")
        void replaysMemberRemovalAfterMembershipIsReadded() throws Exception {
            // Arrange
            final String owner = subject();
            final String member = subject();
            final String ref = projects().createOwnedProject(owner);
            projects()
                    .addProjectMember(ref, owner, ProjectITestFixture.memberRequest(member), true);
            final String key = UUID.randomUUID().toString();

            // Act
            final ResultActions first = projects().removeProjectMember(ref, owner, member, true, key);
            final ResultActions replay = projects().removeProjectMember(ref, owner, member, true, key);
            final ResultActions readd =
                    projects()
                            .addProjectMember(
                                    ref, owner, ProjectITestFixture.memberRequest(member), true);
            final ResultActions accessAfterReadd = projects().getProject(ref, member, false);
            final ResultActions replayAfterReadd =
                    projects().removeProjectMember(ref, owner, member, true, key);
            final ResultActions accessAfterReplay = projects().getProject(ref, member, false);

            // Assert
            first.andExpect(status().isNoContent());
            replay.andExpect(status().isNoContent());
            readd.andExpect(status().isOk());
            accessAfterReadd.andExpect(status().isOk());
            replayAfterReadd.andExpect(status().isNoContent());
            accessAfterReplay.andExpect(status().isOk());
        }
    }
}
