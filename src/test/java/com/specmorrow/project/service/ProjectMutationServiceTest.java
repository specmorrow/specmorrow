package com.specmorrow.project.service;

import java.time.Instant;
import java.util.Optional;

import com.specmorrow.common.fingerprint.ContentFingerprint;
import com.specmorrow.common.service.IdempotencyClaimService;
import com.specmorrow.common.service.IdempotencyClaimService.Claim;
import com.specmorrow.dto.AddProjectMemberRequest;
import com.specmorrow.dto.CreateProjectRequest;
import com.specmorrow.dto.ProjectMemberDto;
import com.specmorrow.dto.RemoveProjectMemberRequest;
import com.specmorrow.project.ProjectTestFixture;
import com.specmorrow.project.configuration.ProjectIdempotencyProperties;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.entity.ProjectMember;
import com.specmorrow.project.exception.InvalidProjectMemberException;
import com.specmorrow.project.exception.ProjectOwnerRemovalException;
import com.specmorrow.project.mapper.ProjectMapper;
import com.specmorrow.project.repository.ProjectMemberRepository;
import com.specmorrow.project.repository.ProjectOperationOutcomeRepository;
import com.specmorrow.project.repository.ProjectRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("ProjectMutationService")
class ProjectMutationServiceTest {
    @Mock
    private ProjectRepository projects;
    @Mock
    private ProjectMemberRepository members;
    @Mock
    private ProjectAccessService access;
    @Mock
    private ProjectMapper mapper;
    @Mock
    private IdempotencyClaimService idempotencyClaims;
    @Mock
    private ProjectOperationOutcomeRepository outcomes;
    @Mock
    private ProjectIdempotencyProperties idempotencyProperties;
    @Mock
    private JsonMapper jsonMapper;

    private ProjectMutationService service;

    @BeforeEach
    void setUp() {
        service = new ProjectMutationService(
                projects, members, access, mapper, idempotencyClaims, outcomes, idempotencyProperties, jsonMapper);
    }

    @Nested
    @DisplayName("create")
    class Create {
        @Test
        @DisplayName("Should create the project and initial owner membership")
        void createsProjectAndInitialOwnerMembership() throws Exception {
            // Arrange
            final CreateProjectRequest request = new CreateProjectRequest("  Example  ");
            when(idempotencyClaims.claim(isNull(), eq("project:create"), isNull()))
                    .thenReturn(new Claim(null, null, false));
            when(projects.saveAndFlush(any(Project.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));
            when(members.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

            // Act
            service.create(request, "owner-sub", null);

            // Assert
            verify(projects).saveAndFlush(any(Project.class));
            verify(members).saveAndFlush(any());
            verify(mapper).toDto(any(Project.class));
        }

        @Test
        @DisplayName("Should protect project name fingerprints with the configured pepper")
        void fingerprintsProjectRequestWithHmac() throws Exception {
            // Arrange
            final CreateProjectRequest request = new CreateProjectRequest("Private project");
            when(jsonMapper.writeValueAsString(request))
                    .thenReturn("{\"name\":\"Private project\"}");
            when(idempotencyProperties.getPepper()).thenReturn("test-pepper");
            when(idempotencyClaims.claim(any(), eq("project:create"), any()))
                    .thenReturn(new Claim(null, null, false));
            when(projects.saveAndFlush(any(Project.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));
            when(members.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

            // Act
            service.create(request, "owner-sub", "key");

            // Assert
            verify(idempotencyClaims)
                    .claim(
                            "key",
                            "project:create",
                            ContentFingerprint.hmacSha256Hex(
                                    "test-pepper", "{\"name\":\"Private project\"}"));
        }

        @Test
        @DisplayName("Should reject a blank name before writing")
        void rejectsBlankNameBeforeWriting() throws Exception {
            // Arrange
            final CreateProjectRequest request = new CreateProjectRequest("  ");
            when(idempotencyClaims.claim(isNull(), eq("project:create"), isNull()))
                    .thenReturn(new Claim(null, null, false));

            // Act / Assert
            assertThrows(
                    ResponseStatusException.class,
                    () -> service.create(request, "owner-sub", null));
            verifyNoInteractions(projects, members, outcomes);
        }
    }

    @Nested
    @DisplayName("addMember")
    class AddMember {
        @Test
        @DisplayName("Should add and map a new member")
        void addsNewMemberAndMapsItToApiDto() throws Exception {
            // Arrange
            final Project project = mock(Project.class);
            final ProjectMember member = mock(ProjectMember.class);
            final AddProjectMemberRequest request = ProjectTestFixture.memberRequest(" member ");
            when(access.requireMembershipManager("ref", "owner", false)).thenReturn(project);
            when(idempotencyClaims.claim(isNull(), eq("project:add-member"), isNull()))
                    .thenReturn(new Claim(null, null, false));
            when(members.findByProjectAndSubjectAndDeletedAtAfter(
                            eq(project), eq("member"), any(Instant.class)))
                    .thenReturn(Optional.empty());
            when(members.saveAndFlush(any(ProjectMember.class))).thenReturn(member);
            when(mapper.toDto(member)).thenReturn(new ProjectMemberDto("member", null, false));

            // Act
            service.addMember("ref", request, "owner", false, null);

            // Assert
            verify(members).saveAndFlush(any(ProjectMember.class));
            verify(mapper).toDto(member);
        }

        @Test
        @DisplayName("Should reject a blank member subject before repository access")
        void rejectsInvalidMemberBeforeRepositoryAccess() throws Exception {
            // Arrange
            final AddProjectMemberRequest request = ProjectTestFixture.memberRequest(" ");
            when(access.requireMembershipManager("ref", "owner", false))
                    .thenReturn(mock(Project.class));
            when(idempotencyClaims.claim(isNull(), eq("project:add-member"), isNull()))
                    .thenReturn(new Claim(null, null, false));

            // Act / Assert
            assertThrows(
                    InvalidProjectMemberException.class,
                    () -> service.addMember("ref", request, "owner", false, null));
            verifyNoInteractions(members);
        }
    }

    @Nested
    @DisplayName("removeMember")
    class RemoveMember {
        @Test
        @DisplayName("Should mark a membership deleted instead of deleting the row")
        void marksMembershipDeletedInsteadOfDeletingRow() throws Exception {
            // Arrange
            final Project project = new Project("Project", "owner");
            final ProjectMember member = new ProjectMember(project, "member");
            final RemoveProjectMemberRequest request = new RemoveProjectMemberRequest("member");
            when(access.requireMembershipManager("ref", "owner", false)).thenReturn(project);
            when(idempotencyClaims.claim(isNull(), eq("project:remove-member"), isNull()))
                    .thenReturn(new Claim(null, null, false));
            when(members.findByProjectAndSubjectAndDeletedAtAfter(
                            eq(project), eq("member"), any(Instant.class)))
                    .thenReturn(Optional.of(member));

            // Act
            service.removeMember("ref", request, "owner", false, null);

            // Assert
            assertTrue(member.isDeleted());
            verify(members)
                    .findByProjectAndSubjectAndDeletedAtAfter(
                            eq(project), eq("member"), any(Instant.class));
        }

        @Test
        @DisplayName("Should refuse owner removal before repository access")
        void refusesOwnerRemovalBeforeRepositoryAccess() throws Exception {
            // Arrange
            final Project project = new Project("Project", "owner");
            final RemoveProjectMemberRequest request = new RemoveProjectMemberRequest("owner");
            when(access.requireMembershipManager("ref", "owner", false)).thenReturn(project);
            when(idempotencyClaims.claim(isNull(), eq("project:remove-member"), isNull()))
                    .thenReturn(new Claim(null, null, false));

            // Act / Assert
            assertThrows(
                    ProjectOwnerRemovalException.class,
                    () -> service.removeMember("ref", request, "owner", false, null));
            verifyNoInteractions(members);
        }
    }
}
