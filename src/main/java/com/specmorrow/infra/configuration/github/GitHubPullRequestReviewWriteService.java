package com.specmorrow.infra.configuration.github;

import java.util.Map;
import java.util.Set;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The only GitHub write: an APPROVE review on one PR head commit (ADR sp-034, SP-RV-0057). */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class GitHubPullRequestReviewWriteService {
    private static final String ACCEPT = "application/vnd.github+json";
    private static final String USER_AGENT = "SpecMorrow";
    private static final String API_VERSION = "2022-11-28";
    // Missing permission, PR gone, PR closed or unreviewable: retrying cannot succeed.
    private static final Set<Integer> REFUSED = Set.of(403, 404, 422);
    private final GitHubFeignClient client;
    private final GitHubInstallationTokenService installationTokens;
    private final GitHubOutboundCallService outbound;

    /** Transient failures and rate limits propagate so the caller can retry. */
    public Result approve(final String appId, final long installationId, final String owner, final String repository,
            final long number, final String headSha, final String body) {
        try {
            final String authorization = "Bearer " + installationTokens.token(appId, installationId, repository,
                    GitHubInstallationTokenService.Purpose.REVIEW_PULL_REQUESTS);
            final Map<String, Object> pr = outbound.execute(() ->
                    client.getPullRequest(authorization, ACCEPT, USER_AGENT, API_VERSION, owner, repository, number));
            if (!"open".equals(pr.get("state")) || !(pr.get("head") instanceof Map<?, ?> head) || !headSha.equals(head.get("sha"))) {
                return Result.NOT_OPEN_AT_HEAD;
            }
            outbound.execute(() -> client.createPullRequestReview(authorization, ACCEPT, USER_AGENT, API_VERSION, owner, repository, number,
                    Map.of("commit_id", headSha, "event", "APPROVE", "body", body)));
            return Result.SUBMITTED;
        } catch (final GitHubClientException refused) {
            if (REFUSED.contains(refused.statusCode())) {
                return Result.REFUSED;
            }
            throw refused;
        }
    }

    public enum Result { SUBMITTED, NOT_OPEN_AT_HEAD, REFUSED }
}
