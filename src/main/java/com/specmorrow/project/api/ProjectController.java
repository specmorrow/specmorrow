package com.specmorrow.project.api;

import java.util.List;

import com.specmorrow.api.ProjectApi;
import com.specmorrow.dto.AddProjectMemberRequest;
import com.specmorrow.dto.CreateProjectRequest;
import com.specmorrow.dto.ProjectDto;
import com.specmorrow.dto.ProjectMemberDto;
import com.specmorrow.dto.RemoveProjectMemberRequest;
import com.specmorrow.dto.UpdateProjectRequest;
import com.specmorrow.project.service.ProjectMutationService;
import com.specmorrow.project.service.ProjectQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequiredArgsConstructor
public class ProjectController implements ProjectApi {
    private final ProjectMutationService mutationService;
    private final ProjectQueryService queryService;

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public ProjectDto createProject(
            final CreateProjectRequest createProjectRequest, final String idempotencyKey) {
        return mutationService.create(createProjectRequest, subject(), idempotencyKey);
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public List<ProjectDto> listProjects() {
        return queryService.listAccessible(subject(), isAdministrator());
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public ProjectDto getProject(final String ref) {
        return queryService.getAccessible(ref, subject(), isAdministrator());
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public ProjectDto updateProject(
            final String ref, final UpdateProjectRequest updateProjectRequest) {
        return mutationService.update(ref, updateProjectRequest, subject(), isAdministrator());
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public void deleteProject(final String ref, final String idempotencyKey) {
        mutationService.remove(ref, subject(), isAdministrator(), idempotencyKey);
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public List<ProjectMemberDto> listProjectMembers(final String ref) {
        return queryService.listMembers(ref, subject());
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public ProjectMemberDto addProjectMember(
            final String ref,
            final AddProjectMemberRequest addProjectMemberRequest,
            final String idempotencyKey) {
        return mutationService.addMember(
                ref, addProjectMemberRequest, subject(), isAdministrator(), idempotencyKey);
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public void removeProjectMember(
            final String ref,
            final RemoveProjectMemberRequest removeRequest,
            final String idempotencyKey) {
        mutationService.removeMember(
                ref, removeRequest, subject(), isAdministrator(), idempotencyKey);
    }

    private String subject() {
        return authentication().getName();
    }

    private boolean isAdministrator() {
        return authentication().getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }

    private Authentication authentication() {
        return SecurityContextHolder.getContext().getAuthentication();
    }
}
