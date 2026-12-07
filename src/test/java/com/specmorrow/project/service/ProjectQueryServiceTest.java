package com.specmorrow.project.service;

import java.time.Instant;
import java.util.List;

import com.specmorrow.dto.ProjectDto;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.mapper.ProjectMapper;
import com.specmorrow.project.repository.ProjectMemberRepository;
import com.specmorrow.project.repository.ProjectRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.BeforeEach;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("ProjectQueryService")
class ProjectQueryServiceTest {
    @Mock
    private ProjectRepository projects;
    @Mock
    private ProjectMemberRepository members;
    @Mock
    private ProjectAccessService access;
    private final ProjectMapper mapper = Mappers.getMapper(ProjectMapper.class);
    private ProjectQueryService service;

    @BeforeEach
    void setUp() {
        service = new ProjectQueryService(projects, members, access, mapper);
    }

    private static Project project(final String internalRef, final String name) {
        final Project project = new Project(name, "owner");
        ReflectionTestUtils.setField(project, "internalRef", internalRef);
        return project;
    }

    @Nested
    @DisplayName("listAccessible")
    class ListAccessible {
        @Test
        @DisplayName("Should list only projects returned by the accessible-project query")
        void listsOnlyProjectsReturnedByAccessibleQuery() {
            // Arrange
            final Project entity = project("ref", "Project");
            when(projects.findAccessibleTo(eq("member"), any(Instant.class)))
                    .thenReturn(List.of(entity));

            // Act
            final List<ProjectDto> result = service.listAccessible("member", false);

            // Assert
            assertEquals(
                    List.of(ProjectDto.builder().internalRef("ref").name("Project").canManage(false).member(true).build()),
                    result);
            verify(projects).findAccessibleTo(eq("member"), any(Instant.class));
        }

        @Test
        @DisplayName("Should list every project for an administrator and report membership")
        void listsEveryProjectForAdministrator() {
            // Arrange
            final Project joined = project("joined", "Joined");
            final Project other = project("other", "Other");
            when(projects.findAllByDeletedAtAfterOrderByCreatedAtDesc(any(Instant.class)))
                    .thenReturn(List.of(joined, other));
            when(access.isMember(joined, "admin")).thenReturn(true);
            when(access.isMember(other, "admin")).thenReturn(false);

            // Act
            final List<ProjectDto> result = service.listAccessible("admin", true);

            // Assert
            assertEquals(
                    List.of(
                            ProjectDto.builder().internalRef("joined").name("Joined").canManage(true).member(true).build(),
                            ProjectDto.builder().internalRef("other").name("Other").canManage(true).member(false).build()),
                    result);
        }
    }
}
