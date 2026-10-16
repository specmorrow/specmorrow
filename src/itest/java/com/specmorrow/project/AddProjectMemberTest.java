package com.specmorrow.project;

import com.specmorrow.BaseIntegrationTest;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("AddProjectMember")
@RequiredArgsConstructor
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class AddProjectMemberTest extends BaseIntegrationTest {
    private final JdbcTemplate jdbcTemplate;

    @Nested
    @DisplayName("addProjectMember")
    class Add {
        @Test
        @DisplayName("Should grant project access and record membership audit history")
        void grantsProjectAccess() throws Exception {
            // Arrange
            final String owner = subject();
            final String member = subject();
            final String ref = projects().createOwnedProject(owner);
            final Long auditRowsBefore =
                    jdbcTemplate.queryForObject(
                            "select count(*) from project_member_audit", Long.class);

            // Act
            final ResultActions added =
                    projects()
                            .addProjectMember(
                                    ref, owner, ProjectITestFixture.memberRequest(member), true);
            final ResultActions accessAfterAdd = projects().getProject(ref, member, false);
            final ResultActions repeatedAdd =
                    projects()
                            .addProjectMember(
                                    ref, owner, ProjectITestFixture.memberRequest(member), true);
            final ResultActions members = projects().listProjectMembers(ref, owner);

            // Assert
            added.andExpect(status().isOk()).andExpect(jsonPath("$.subject").value(member));
            accessAfterAdd.andExpect(status().isOk());
            repeatedAdd.andExpect(status().isOk());
            members.andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
            assertTrue(
                    jdbcTemplate.queryForObject(
                                    "select count(*) from project_member_audit", Long.class)
                            > auditRowsBefore);
        }

        @Test
        @DisplayName("Should allow administrators and deny owners or members without the role")
        void enforcesMemberAdditionPermissions() throws Exception {
            // Arrange
            final String owner = subject();
            final String member = subject();
            final String newMember = subject();
            final String ref = projects().createOwnedProject(owner);
            projects()
                    .addProjectMember(ref, owner, ProjectITestFixture.memberRequest(member), true)
                    .andExpect(status().isOk());

            // Act
            final ResultActions ownerWithoutRole =
                    projects()
                            .addProjectMember(
                                    ref, owner, ProjectITestFixture.memberRequest(subject()), false);
            final ResultActions memberAdd =
                    projects()
                            .addProjectMember(
                                    ref, member, ProjectITestFixture.memberRequest(subject()), false);
            final ResultActions administratorAdd =
                    projects()
                            .addProjectMember(
                                    ref, subject(), ProjectITestFixture.memberRequest(newMember), true);
            final ResultActions members = projects().listProjectMembers(ref, owner);

            // Assert
            ownerWithoutRole.andExpect(status().isForbidden());
            memberAdd.andExpect(status().isForbidden());
            administratorAdd.andExpect(status().isOk()).andExpect(jsonPath("$.subject").value(newMember));
            members.andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(3)));
        }

        @Test
        @DisplayName("Should hide a project from a non-administrator outside it when adding a member")
        void hidesProjectFromOutsiderWhenAddingMember() throws Exception {
            // Arrange
            final String ref = projects().createOwnedProject(subject());

            // Act
            final ResultActions response =
                    projects()
                            .addProjectMember(
                                    ref, subject(), ProjectITestFixture.memberRequest(subject()), false);

            // Assert
            response.andExpect(status().isNotFound());
        }
    }
}
