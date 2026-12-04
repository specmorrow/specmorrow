package com.specmorrow.project.service;

import java.time.Instant;

import com.specmorrow.infra.configuration.security.CallerRoles;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.exception.ProjectAccessDeniedException;
import com.specmorrow.project.exception.ProjectMembershipRequiredException;
import com.specmorrow.project.exception.ProjectNotFoundException;
import com.specmorrow.project.repository.ProjectMemberRepository;
import com.specmorrow.project.repository.ProjectRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ProjectAccessService {
    private final ProjectRepository projects;
    private final ProjectMemberRepository members;
    private final CallerRoles callerRoles;

    /** Owner, active member, or any administrator (sp-027); everyone else gets a non-disclosing 404. */
    public Project requireAccess(final String internalRef, final String subject) {
        return requireAccess(internalRef, subject, callerRoles.isAdministrator());
    }

    /** Only administrators manage a project; others with access are denied, others get 404. */
    public Project requireMembershipManager(
            final String internalRef, final String subject, final boolean administrator) {
        final Project project = requireAccess(internalRef, subject, administrator);
        if (!administrator) {
            throw new ProjectAccessDeniedException();
        }
        return project;
    }

    /** Owner or active member only; an administrator who is not a member is denied. */
    public Project requireMember(final String internalRef, final String subject) {
        final Project project = requireAccess(internalRef, subject);
        if (!isMember(project, subject)) {
            throw new ProjectMembershipRequiredException();
        }
        return project;
    }

    public boolean isMember(final Project project, final String subject) {
        return project.getOwnerSubject().equals(subject)
                || members.existsByProjectAndSubjectAndDeletedAtAfter(project, subject, Instant.now());
    }

    private Project requireAccess(
            final String internalRef, final String subject, final boolean administrator) {
        final Project project =
                projects.findByInternalRefAndDeletedAtAfter(internalRef, Instant.now())
                        .orElseThrow(ProjectNotFoundException::new);
        if (!administrator && !isMember(project, subject)) {
            throw new ProjectNotFoundException();
        }
        return project;
    }
}
