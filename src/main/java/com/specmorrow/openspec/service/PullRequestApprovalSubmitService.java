package com.specmorrow.openspec.service;

import java.time.Instant;

import com.specmorrow.infra.configuration.github.GitHubPullRequestReviewWriteService;
import com.specmorrow.infra.configuration.github.GitHubPullRequestReviewWriteService.Result;
import com.specmorrow.openspec.repository.GitHubRepositoryBindingRepository;
import com.specmorrow.project.entity.Project;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Submits a PR approval through the project's active GitHub binding (SP-RV-0057, ADR sp-034). */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PullRequestApprovalSubmitService {
    private final GitHubRepositoryBindingRepository bindings;
    private final GitHubPullRequestReviewWriteService reviews;

    /** A disconnected or replaced repository has no installation to act through, so nothing is sent. */
    public Result approve(final Project project, final long repositoryId, final long number, final String headSha, final String body) {
        return bindings.findByProjectAndDeletedAtAfter(project, Instant.now())
                .filter(binding -> binding.getRepositoryId() == repositoryId)
                .map(binding -> reviews.approve(binding.getAppId(), binding.getInstallationId(), binding.getOwner(),
                        binding.getRepository(), number, headSha, body))
                .orElse(Result.NOT_OPEN_AT_HEAD);
    }
}
