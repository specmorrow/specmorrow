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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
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
    @Mock
    private ProjectMapper mapper;
    @InjectMocks
    private ProjectQueryService service;

    @Nested
    @DisplayName("listAccessible")
    class ListAccessible {
        @Test
        @DisplayName("Should list only projects returned by the accessible-project query")
        void listsOnlyProjectsReturnedByAccessibleQuery() {
            // Arrange
            final Project entity = mock(Project.class);
            final ProjectDto dto = ProjectDto.builder().internalRef("ref").name("Project").build();
            when(projects.findAccessibleTo(eq("member"), any(Instant.class)))
                    .thenReturn(List.of(entity));
            when(mapper.toDto(entity, false, true)).thenReturn(dto);

            // Act
            final List<ProjectDto> result = service.listAccessible("member", false);

            // Assert
            assertEquals(List.of(dto), result);
            verify(projects).findAccessibleTo(eq("member"), any(Instant.class));
        }

        @Test
        @DisplayName("Should list every project for an administrator and report membership")
        void listsEveryProjectForAdministrator() {
            // Arrange
            final Project joined = mock(Project.class);
            final Project other = mock(Project.class);
            final ProjectDto joinedDto = ProjectDto.builder().internalRef("joined").build();
            final ProjectDto otherDto = ProjectDto.builder().internalRef("other").build();
            when(projects.findAllByDeletedAtAfterOrderByCreatedAtDesc(any(Instant.class)))
                    .thenReturn(List.of(joined, other));
            when(access.isMember(joined, "admin")).thenReturn(true);
            when(access.isMember(other, "admin")).thenReturn(false);
            when(mapper.toDto(joined, true, true)).thenReturn(joinedDto);
            when(mapper.toDto(other, true, false)).thenReturn(otherDto);

            // Act
            final List<ProjectDto> result = service.listAccessible("admin", true);

            // Assert
            assertEquals(List.of(joinedDto, otherDto), result);
        }
    }
}
