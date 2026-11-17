package com.specmorrow.openspec.service;

import java.time.Instant;

import com.specmorrow.common.entity.DeletedReason;
import com.specmorrow.openspec.repository.GitHubRepositoryBindingRepository;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.service.ProjectRemovalListener;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Snapshots and PR rows stay: every read reaches them through the active project or binding. */
@Service
@RequiredArgsConstructor
public class GitHubConnectionProjectRemoval implements ProjectRemovalListener {
    private final GitHubRepositoryBindingRepository bindings;

    @Override
    public void projectRemoved(final Project project, final Instant at) {
        bindings.findByProjectAndDeletedAtAfter(project, at).ifPresent(binding -> binding.delete(at, DeletedReason.ARCHIVED));
    }
}
