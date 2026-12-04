package com.specmorrow.openspec.service;

import java.time.Instant;
import java.util.List;

import com.specmorrow.dto.GitHubConnectionDto;
import com.specmorrow.infra.configuration.github.GitHubAppProperties;
import com.specmorrow.openspec.mapper.OpenSpecSnapshotMapper;
import com.specmorrow.openspec.repository.GitHubRepositoryBindingRepository;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.service.ProjectAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class GitHubRepositoryBindingQueryService {
    private final ProjectAccessService access;
    private final GitHubRepositoryBindingRepository bindings;
    private final OpenSpecSnapshotMapper mapper;
    private final GitHubAppProperties apps;

    public GitHubConnectionDto get(final String ref, final String subject) {
        final Project project = access.requireAccess(ref, subject);
        return bindings.findByProjectAndDeletedAtAfter(project, Instant.now())
                .map(mapper::connection)
                .orElseGet(() -> new GitHubConnectionDto().connected(false));
    }

    public List<String> listApps(final String ref, final String subject) {
        access.requireAccess(ref, subject);
        return apps.apps().stream()
                .filter(app -> app.appId() != null && !app.appId().isBlank())
                .filter(app -> app.privateKey() != null && !app.privateKey().isBlank())
                .map(GitHubAppProperties.App::appId)
                .toList();
    }
}
