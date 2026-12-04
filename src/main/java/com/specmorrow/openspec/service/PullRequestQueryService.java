package com.specmorrow.openspec.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.specmorrow.dto.ChangePullRequestCollectionDto;
import com.specmorrow.dto.ChangePullRequestDto;
import com.specmorrow.dto.ChangePullRequestsFilter;
import com.specmorrow.dto.OpenSpecSnapshotDto;
import com.specmorrow.infra.configuration.github.GitSourceCache;
import com.specmorrow.openspec.entity.GitHubRepositoryBinding;
import com.specmorrow.openspec.repository.GitHubRepositoryBindingRepository;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.exception.ProjectNotFoundException;
import com.specmorrow.project.service.ProjectAccessService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PullRequestQueryService {
    private final ProjectAccessService access;
    private final GitHubRepositoryBindingRepository bindings;
    private final PullRequestPersistenceService persistence;
    private final GitSourceCache cache;

    public List<ChangePullRequestDto> mergedInto(final Project project, final OpenSpecSnapshotDto snapshot) {
        final List<ChangePullRequestDto> result = new ArrayList<>();
        for (final GitHubRepositoryBinding binding : bindings.findAllByProjectOrderByIdDesc(project)) {
            if (binding.getRepositoryId() != snapshot.getRepositoryId()) {
                continue;
            }
            final GitSourceCache.Scope scope = new GitSourceCache.Scope(binding.getAppId(),
                    binding.getInstallationId(), binding.getRepositoryId(), binding.getOwner(), binding.getRepository());
            for (final ChangePullRequestDto pr : persistence.read(binding.getId()).getPullRequests()) {
                final String merge = pr.getMergeCommitSha();
                if (pr.getState() == ChangePullRequestDto.StateEnum.MERGED && merge != null && merge.matches("(?:[0-9a-f]{40}|[0-9a-f]{64})")
                        && pr.getBaseRef().equals(snapshot.getDefaultBranch())
                        && (merge.equals(snapshot.getSourceCommitSha()) || containsMerge(scope, snapshot.getSourceCommitSha(), merge))) {
                    result.add(pr);
                }
            }
        }
        return result;
    }

    private boolean containsMerge(final GitSourceCache.Scope scope, final String tip, final String merge) {
        try {
            return cache.read(scope, git -> git.containsCommit(tip, merge));
        } catch (final RuntimeException unavailable) {
            log.warn("Merge ancestry unavailable for repository {}: {}", scope.repositoryId(), unavailable.getClass().getSimpleName());
            return false;
        }
    }

    /** One PR revision when the filter names one, otherwise the open PRs or, with history, every PR of every binding. */
    public ChangePullRequestCollectionDto list(final String ref, final String subject, final ChangePullRequestsFilter filter,
            final boolean externalReviewer) {
        final ChangePullRequestsFilter selected = filter == null ? new ChangePullRequestsFilter() : filter;
        if (selected.getPullRequest() != null || selected.getHeadSha() != null || selected.getSourceRepository() != null) {
            return ScenarioRedaction.forReader(new ChangePullRequestCollectionDto().available(true).pullRequests(List.of(
                    revision(ref, subject, selected.getPullRequest(), selected.getHeadSha(), false, selected.getSourceRepository()))),
                    externalReviewer);
        }
        return ScenarioRedaction.forReader(list(ref, subject, Boolean.TRUE.equals(selected.getIncludeHistory())), externalReviewer);
    }

    public ChangePullRequestCollectionDto list(final String ref, final String subject, final boolean history) {
        final Project project = access.requireAccess(ref, subject);
        final List<GitHubRepositoryBinding> sources = history
                ? bindings.findAllByProjectOrderByIdDesc(project)
                : bindings.findByProjectAndDeletedAtAfter(project, Instant.now()).map(List::of)
                        .orElseGet(() -> bindings.findAllByProjectOrderByIdDesc(project).stream().limit(1).toList());
        final ChangePullRequestCollectionDto result = sources.isEmpty()
                ? new ChangePullRequestCollectionDto().available(false).pullRequests(new ArrayList<>())
                : persistence.read(sources.getFirst().getId());
        if (history) {
            final List<ChangePullRequestDto> all = new ArrayList<>();
            sources.forEach(binding -> all.addAll(persistence.read(binding.getId()).getPullRequests()));
            result.pullRequests(all);
        } else {
            result.pullRequests(result.getPullRequests().stream().filter(pr -> pr.getState() == ChangePullRequestDto.StateEnum.OPEN).toList());
        }
        return result;
    }

    public ChangePullRequestDto revision(final String ref, final String subject, final Long number, final String sha, final boolean writable, final Long repositoryId) {
        final Project project = access.requireAccess(ref, subject);
        if (repositoryId == null) {
            throw new ProjectNotFoundException();
        }
        for (final GitHubRepositoryBinding binding : bindings.findAllByProjectOrderByIdDesc(project)) {
            if (binding.getRepositoryId() != repositoryId) {
                continue;
            }
            try {
                final ChangePullRequestDto revision = persistence.revision(binding.getId(), number, sha);
                if (writable && (binding.isDeleted() || persistence.read(binding.getId()).getPullRequests().stream()
                        .noneMatch(pr -> pr.getNumber().equals(number) && pr.getHeadSha().equals(sha) && pr.getState() == ChangePullRequestDto.StateEnum.OPEN))) {
                    throw new ProjectNotFoundException();
                }
                return revision;
            } catch (final ProjectNotFoundException missing) {
                if (writable) {
                    continue;
                }
            }
        }
        throw new ProjectNotFoundException();
    }
}
