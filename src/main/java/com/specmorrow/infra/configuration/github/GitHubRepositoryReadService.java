package com.specmorrow.infra.configuration.github;

import java.util.List;
import java.util.Map;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class GitHubRepositoryReadService {
    private static final String ACCEPT = "application/vnd.github+json";
    private static final String USER_AGENT = "SpecMorrow";
    private static final String API_VERSION = "2022-11-28";
    private final GitHubFeignClient client;
    private final GitHubInstallationTokenService installationTokens;
    private final GitHubOutboundCallService outbound;

    public RepositoryHead verifyRepository(
            final String appId,
            final long installationId,
            final String owner,
            final String repository) {
        final String token = installationTokens.token(appId, installationId, repository,
                GitHubInstallationTokenService.Purpose.READ_CONTENTS);
        final String authorization = "Bearer " + token;
        final Map<String, Object> remote =
                outbound.execute(
                        () ->
                                client.getRepository(
                                        authorization,
                                        ACCEPT,
                                        USER_AGENT,
                                        API_VERSION,
                                        owner,
                                        repository));
        final Object repositoryId = remote.get("id");
        final Object branchValue = remote.get("default_branch");
        if (!(repositoryId instanceof Number id)
                || !(branchValue instanceof String branch)
                || branch.isBlank()) {
            throw new GitHubClientException(502);
        }
        final List<Map<String, Object>> commits =
                outbound.execute(
                        () ->
                                client.listCommits(
                                        authorization,
                                        ACCEPT,
                                        USER_AGENT,
                                        API_VERSION,
                                        owner,
                                        repository,
                                        branch,
                                        1));
        if (commits.isEmpty()
                || !(commits.getFirst().get("sha") instanceof String sha)
                || sha.isBlank()) {
            throw new GitHubClientException(502);
        }
        return new RepositoryHead(id.longValue(), owner, repository, branch, sha);
    }

    public record RepositoryHead(
            long repositoryId,
            String owner,
            String repository,
            String defaultBranch,
            String headSha) { }
}
