package com.specmorrow.project.service;

import java.time.Instant;
import java.util.List;

import com.specmorrow.dto.ProjectDto;
import com.specmorrow.dto.ProjectMemberDto;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.mapper.ProjectMapper;
import com.specmorrow.project.repository.ProjectMemberRepository;
import com.specmorrow.project.repository.ProjectRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ProjectQueryService {
    private final ProjectRepository projects;
    private final ProjectMemberRepository members;
    private final ProjectAccessService access;
    private final ProjectMapper mapper;

    public List<ProjectDto> listAccessible(final String subject, final boolean administrator) {
        final Instant now = Instant.now();
        if (!administrator) {
            // Everything in the accessible list is owned or joined.
            return projects.findAccessibleTo(subject, now).stream()
                    .map(project -> mapper.toDto(project, false, true))
                    .toList();
        }
        // shortcut: one membership query per project, fine at workspace scale; batch it if lists grow large.
        return projects.findAllByDeletedAtAfterOrderByCreatedAtDesc(now).stream()
                .map(project -> mapper.toDto(project, true, access.isMember(project, subject)))
                .toList();
    }

    public ProjectDto getAccessible(
            final String internalRef, final String subject, final boolean administrator) {
        final Project project = access.requireAccess(internalRef, subject);
        return mapper.toDto(project, administrator, access.isMember(project, subject));
    }

    public List<ProjectMemberDto> listMembers(final String internalRef, final String subject) {
        final Project project = access.requireAccess(internalRef, subject);
        return members
                .findAllByProjectAndDeletedAtAfterOrderByCreatedAtAscSubjectAsc(
                        project, Instant.now())
                .stream()
                .map(mapper::toDto)
                .toList();
    }
}
