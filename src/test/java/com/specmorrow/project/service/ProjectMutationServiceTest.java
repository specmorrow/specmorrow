package com.specmorrow.project.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.specmorrow.common.entity.IdempotencyKey;
import com.specmorrow.common.exception.IdempotencyKeyReusedException;
import com.specmorrow.common.fingerprint.ContentFingerprint;
import com.specmorrow.common.service.IdempotencyClaimService;
import com.specmorrow.common.service.IdempotencyClaimService.Claim;
import com.specmorrow.dto.AddProjectMemberRequest;
import com.specmorrow.dto.CreateProjectRequest;
import com.specmorrow.dto.ProjectDto;
import com.specmorrow.dto.ProjectMemberDto;
import com.specmorrow.dto.RemoveProjectMemberRequest;
import com.specmorrow.project.ProjectTestFixture;
import com.specmorrow.project.configuration.ProjectIdempotencyProperties;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.entity.ProjectMember;
import com.specmorrow.project.entity.ProjectOperationOutcome;
import com.specmorrow.project.exception.InvalidProjectMemberException;
import com.specmorrow.project.exception.ProjectAccessDeniedException;
import com.specmorrow.project.exception.ProjectNotFoundException;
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
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("ProjectMutationService")
class ProjectMutationServiceTest {
    private static final String REMOVE_OPERATION = "project:remove";

    @Mock
    private ProjectRepository projects;
    @Mock
    private ProjectMemberRepository members;
    @Mock
    private ProjectAccessService access;
    private final ProjectMapper mapper = Mappers.getMapper(ProjectMapper.class);
    @Mock
    private IdempotencyClaimService idempotencyClaims;
    @Mock
    private ProjectOperationOutcomeRepository outcomes;
    @Mock
    private ProjectIdempotencyProperties idempotencyProperties;
    @Mock
    private JsonMapper jsonMapper;
    @Mock
    private ProjectRemovalListener listener;

    private ProjectMutationService service;

    @BeforeEach
    void setUp() {
        service = new ProjectMutationService(
                projects, members, access, mapper, idempotencyClaims, outcomes, idempotencyProperties, jsonMapper,
                List.of(listener));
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
            when(projects.save(any(Project.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));
            when(members.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

            // Act
            final ProjectDto result = service.create(request, "owner-sub", null);

            // Assert
            verify(projects).save(any(Project.class));
            verify(members).save(any());
            assertEquals("Example", result.getName());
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
            when(projects.save(any(Project.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));
            when(members.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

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
            final ProjectMember member = new ProjectMember(new Project("Example", "owner"), "member");
            final AddProjectMemberRequest request = ProjectTestFixture.memberRequest(" member ");
            when(access.requireMembershipManager("ref", "owner", false)).thenReturn(project);
            when(idempotencyClaims.claim(isNull(), eq("project:add-member"), isNull()))
                    .thenReturn(new Claim(null, null, false));
            when(members.findByProjectAndSubjectAndDeletedAtAfter(
                            eq(project), eq("member"), any(Instant.class)))
                    .thenReturn(Optional.empty());
            when(members.save(any(ProjectMember.class))).thenReturn(member);

            // Act
            final ProjectMemberDto result = service.addMember("ref", request, "owner", false, null);

            // Assert
            verify(members).save(any(ProjectMember.class));
            assertEquals("member", result.getSubject());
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

    @Nested
    @DisplayName("remove")
    class Remove {
        private Project project;

        @BeforeEach
        void setUp() {
            project = new Project("Project", "owner");
            ReflectionTestUtils.setField(project, "id", 7L);
            project.onCreate();
            lenient().when(idempotencyProperties.getPepper()).thenReturn("pepper");
        }

        @Test
        @DisplayName("Should soft-delete the project, its members and tell every listener")
        void removesProjectAndLinkedData() {
            // Arrange
            final ProjectMember member = new ProjectMember(project, "member");
            when(projects.findByInternalRef("ref")).thenReturn(Optional.of(project));
            when(idempotencyClaims.claim(isNull(), eq(REMOVE_OPERATION), isNull())).thenReturn(new Claim(null, null, false));
            when(members.findAllByProjectAndDeletedAtAfterOrderByCreatedAtAscSubjectAsc(eq(project), any(Instant.class)))
                    .thenReturn(List.of(member));

            // Act
            service.remove("ref", "admin", true, null);

            // Assert
            assertThat(project.isDeleted()).isTrue();
            assertThat(member.isDeleted()).isTrue();
            verify(projects).lock(project);
            verify(listener).projectRemoved(eq(project), any(Instant.class));
            verify(outcomes, never()).save(any());
        }

        @Test
        @DisplayName("Should record the outcome when a key is supplied")
        void recordsOutcome() {
            // Arrange
            when(projects.findByInternalRef("ref")).thenReturn(Optional.of(project));
            when(idempotencyClaims.claim(eq("key"), eq(REMOVE_OPERATION), anyString())).thenReturn(new Claim(null, 11L, false));

            // Act
            service.remove("ref", "admin", true, "key");

            // Assert
            verify(outcomes).save(any(ProjectOperationOutcome.class));
        }

        @Test
        @DisplayName("Should let the access check deny a caller without the role before anything is read")
        void deniesNonAdministrator() {
            // Arrange
            when(access.requireMembershipManager("ref", "owner", false)).thenThrow(new ProjectAccessDeniedException());

            // Act / Assert
            assertThatThrownBy(() -> service.remove("ref", "owner", false, null)).isInstanceOf(ProjectAccessDeniedException.class);
            verifyNoInteractions(projects, idempotencyClaims, listener);
        }

        @Test
        @DisplayName("Should return not found for an already removed project without a replay")
        void rejectsRemovedProject() {
            // Arrange
            project.delete(Instant.now());
            when(projects.findByInternalRef("ref")).thenReturn(Optional.of(project));
            when(idempotencyClaims.claim(isNull(), eq(REMOVE_OPERATION), isNull())).thenReturn(new Claim(null, null, false));

            // Act / Assert
            assertThatThrownBy(() -> service.remove("ref", "admin", true, null)).isInstanceOf(ProjectNotFoundException.class);
            verifyNoInteractions(listener);
        }

        @Test
        @DisplayName("Should replay a removal of the same project without repeating it")
        void replaysRemoval() {
            // Arrange
            project.delete(Instant.now());
            when(projects.findByInternalRef("ref")).thenReturn(Optional.of(project));
            when(idempotencyClaims.claim(eq("key"), eq(REMOVE_OPERATION), anyString())).thenReturn(new Claim(mock(IdempotencyKey.class), 11L, false));
            when(outcomes.findById(11L)).thenReturn(Optional.of(new ProjectOperationOutcome(11L, project, null)));

            // Act
            service.remove("ref", "admin", true, "key");

            // Assert
            verifyNoInteractions(listener, members);
        }

        @Test
        @DisplayName("Should return not found when the key's outcome belongs to another project, before reporting a mismatch")
        void rejectsOutcomeOfAnotherProject() {
            // Arrange
            final Project other = new Project("Other", "owner");
            ReflectionTestUtils.setField(other, "id", 8L);
            when(projects.findByInternalRef("ref")).thenReturn(Optional.of(project));
            when(idempotencyClaims.claim(eq("key"), eq(REMOVE_OPERATION), anyString())).thenReturn(new Claim(mock(IdempotencyKey.class), 11L, true));
            when(outcomes.findById(11L)).thenReturn(Optional.of(new ProjectOperationOutcome(11L, other, null)));

            // Act / Assert
            assertThatThrownBy(() -> service.remove("ref", "admin", true, "key")).isInstanceOf(ProjectNotFoundException.class);
            assertThat(project.isDeleted()).isFalse();
        }

        @Test
        @DisplayName("Should report a reused key for the same project with different content")
        void rejectsContentMismatch() {
            // Arrange
            when(projects.findByInternalRef("ref")).thenReturn(Optional.of(project));
            when(idempotencyClaims.claim(eq("key"), eq(REMOVE_OPERATION), anyString())).thenReturn(new Claim(mock(IdempotencyKey.class), 11L, true));
            when(outcomes.findById(11L)).thenReturn(Optional.of(new ProjectOperationOutcome(11L, project, null)));

            // Act / Assert
            assertThatThrownBy(() -> service.remove("ref", "admin", true, "key")).isInstanceOf(IdempotencyKeyReusedException.class);
        }

        @Test
        @DisplayName("Should return not found for an unknown project")
        void rejectsUnknownProject() {
            // Arrange
            when(projects.findByInternalRef("ref")).thenReturn(Optional.empty());

            // Act / Assert
            assertThatThrownBy(() -> service.remove("ref", "admin", true, null)).isInstanceOf(ProjectNotFoundException.class);
        }
    }
}
