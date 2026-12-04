package com.specmorrow.project;

import com.specmorrow.BaseIntegrationTest;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.web.servlet.ResultActions;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("RemoveProjectMember")
@RequiredArgsConstructor
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class RemoveProjectMemberTest extends BaseIntegrationTest {
    private final JdbcTemplate jdbcTemplate;

    @Nested
    @DisplayName("removeProjectMember")
    class Remove {
        @Test
        @DisplayName("Should revoke project access after membership removal")
        void revokesProjectAccess() throws Exception {
            // Arrange
            final String owner = subject();
            final String member = subject();
            final String ref = projects().createOwnedProject(owner);
            projects()
                    .addProjectMember(ref, owner, ProjectITestFixture.memberRequest(member), true);
            final Long auditRowsBefore =
                    jdbcTemplate.queryForObject(
                            "select count(*) from project_member_audit", Long.class);

            // Act
            final ResultActions removed = projects().removeProjectMember(ref, owner, member, true);
            final ResultActions accessAfterRemoval = projects().getProject(ref, member, false);

            // Assert
            removed.andExpect(status().isNoContent());
            accessAfterRemoval.andExpect(status().isNotFound());
            assertTrue(
                    jdbcTemplate.queryForObject(
                                    "select count(*) from project_member_audit", Long.class)
                            > auditRowsBefore);
        }

        @Test
        @DisplayName("Should reject removing the project owner")
        void rejectsOwnerRemoval() throws Exception {
            // Arrange
            final String owner = subject();
            final String ref = projects().createOwnedProject(owner);

            // Act
            final ResultActions removal = projects().removeProjectMember(ref, owner, owner, true);

            // Assert
            removal.andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Should let an unassigned administrator remove a member and deny the owner without the role")
        void enforcesMemberRemovalPermissions() throws Exception {
            // Arrange
            final String owner = subject();
            final String member = subject();
            final String ref = projects().createOwnedProject(owner);
            projects()
                    .addProjectMember(ref, owner, ProjectITestFixture.memberRequest(member), true)
                    .andExpect(status().isOk());

            // Act
            final ResultActions ownerWithoutRole = projects().removeProjectMember(ref, owner, member, false);
            final ResultActions administratorRemoval =
                    projects().removeProjectMember(ref, subject(), member, true);

            // Assert
            ownerWithoutRole.andExpect(status().isForbidden());
            administratorRemoval.andExpect(status().isNoContent());
        }
    }
}
