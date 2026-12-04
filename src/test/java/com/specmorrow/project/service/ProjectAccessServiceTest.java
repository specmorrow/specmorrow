package com.specmorrow.project.service;

import java.time.Instant;
import java.util.Optional;

import com.specmorrow.infra.configuration.security.CallerRoles;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.repository.ProjectMemberRepository;
import com.specmorrow.project.repository.ProjectRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("ProjectAccessService")
class ProjectAccessServiceTest {
    @Mock
    private ProjectRepository projects;
    @Mock
    private ProjectMemberRepository members;
    @Mock
    private CallerRoles callerRoles;
    @InjectMocks
    private ProjectAccessService service;
    private final Project project = mock(Project.class);

    @BeforeEach
    void setUp() {
        when(projects.findByInternalRefAndDeletedAtAfter(eq("ref"), any(Instant.class)))
                .thenReturn(Optional.of(project));
        lenient().when(project.getOwnerSubject()).thenReturn("owner");
    }

    private void member(final String subject, final boolean active) {
        lenient()
                .when(members.existsByProjectAndSubjectAndDeletedAtAfter(
                        eq(project), eq(subject), any(Instant.class)))
                .thenReturn(active);
    }

    @Nested
    @DisplayName("requireAccess")
    class RequireAccess {
        @Test
        @DisplayName("Should let an unassigned administrator read any project")
        void letsUnassignedAdministratorRead() {
            // Arrange
            when(callerRoles.isAdministrator()).thenReturn(true);

            // Act
            final Project actual = service.requireAccess("ref", "admin");

            // Assert
            assertEquals(project, actual);
        }

        @Test
        @DisplayName("Should hide a project from a non-administrator outside it")
        void hidesProjectFromOutsider() {
            // Arrange
            when(callerRoles.isAdministrator()).thenReturn(false);
            member("outsider", false);

            // Act
            final ResponseStatusException error =
                    assertThrows(ResponseStatusException.class, () -> service.requireAccess("ref", "outsider"));

            // Assert
            assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        }
    }

    @Nested
    @DisplayName("requireMembershipManager")
    class RequireMembershipManager {
        @Test
        @DisplayName("Should let an unassigned administrator manage membership")
        void letsUnassignedAdministratorManage() {
            // Act
            final Project actual = service.requireMembershipManager("ref", "admin", true);

            // Assert
            assertEquals(project, actual);
        }

        @Test
        @DisplayName("Should deny the owner without the administrator role")
        void deniesOwnerWithoutAdministratorRole() {
            // Act
            final ResponseStatusException error =
                    assertThrows(
                            ResponseStatusException.class,
                            () -> service.requireMembershipManager("ref", "owner", false));

            // Assert
            assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        }

        @Test
        @DisplayName("Should hide a project from a non-administrator outside it")
        void hidesProjectFromOutsider() {
            // Arrange
            member("outsider", false);

            // Act
            final ResponseStatusException error =
                    assertThrows(
                            ResponseStatusException.class,
                            () -> service.requireMembershipManager("ref", "outsider", false));

            // Assert
            assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        }
    }

    @Nested
    @DisplayName("requireMember")
    class RequireMember {
        @Test
        @DisplayName("Should accept an active member")
        void acceptsActiveMember() {
            // Arrange
            when(callerRoles.isAdministrator()).thenReturn(false);
            member("member", true);

            // Act
            final Project actual = service.requireMember("ref", "member");

            // Assert
            assertEquals(project, actual);
        }

        @Test
        @DisplayName("Should deny an unassigned administrator")
        void deniesUnassignedAdministrator() {
            // Arrange
            when(callerRoles.isAdministrator()).thenReturn(true);
            member("admin", false);

            // Act
            final ResponseStatusException error =
                    assertThrows(ResponseStatusException.class, () -> service.requireMember("ref", "admin"));

            // Assert
            assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        }
    }
}
