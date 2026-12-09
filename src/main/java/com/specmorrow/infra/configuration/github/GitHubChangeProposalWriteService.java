package com.specmorrow.infra.configuration.github;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The write behind a change proposal (SP-K-0013, SP-K-0016, ADR sp-041): a branch {@code specmorrow/<name>} with one
 * commit that only adds files under {@code openspec/changes/<name>/}, and a pull request from it. It never merges and
 * never touches an existing path.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class GitHubChangeProposalWriteService {
    private static final String ACCEPT = "application/vnd.github+json";
    private static final String USER_AGENT = "SpecMorrow";
    private static final String API_VERSION = "2022-11-28";
    private final GitHubFeignClient client;
    private final GitHubInstallationTokenService installationTokens;
    private final GitHubOutboundCallService outbound;

    public enum Status { OPENED, NAME_IN_USE, NOT_PERMITTED }

    /** {@code number} and {@code url} are set only when OPENED. */
    public record Result(Status status, long number, String url) { }

    /** Everything needed to open one proposal; {@code files} are paths relative to the change folder. */
    public record Request(String appId, long installationId, String owner, String repository, String defaultBranch,
            String name, Map<String, String> files, String title, String body) { }

    /**
     * Transient failures and rate limits propagate so the caller can retry. A failure after the branch exists deletes
     * the branch first (SP-K-0016).
     */
    public Result open(final Request request) {
        final String authorization;
        try {
            authorization = "Bearer " + installationTokens.token(request.appId(), request.installationId(),
                    request.repository(), GitHubInstallationTokenService.Purpose.PROPOSE_CHANGE);
        } catch (final GitHubClientException refused) {
            // GitHub answers 403 or 422 when the installation has not accepted the requested permissions.
            if (refused.statusCode() == 403 || refused.statusCode() == 422) {
                return new Result(Status.NOT_PERMITTED, 0, null);
            }
            throw refused;
        }
        final String owner = request.owner();
        final String repository = request.repository();
        final String name = request.name();
        try {
            if (exists(() -> client.getProposalBranch(authorization, ACCEPT, USER_AGENT, API_VERSION, owner, repository, name))) {
                return new Result(Status.NAME_IN_USE, 0, null);
            }
            if (exists(() -> client.getChangeFolder(authorization, ACCEPT, USER_AGENT, API_VERSION, owner, repository, name,
                    request.defaultBranch()))) {
                return new Result(Status.NAME_IN_USE, 0, null);
            }
            final String head = string(outbound.execute(() -> client.listCommits(authorization, ACCEPT, USER_AGENT, API_VERSION,
                    owner, repository, request.defaultBranch(), 1)).stream().findFirst().orElseThrow(() -> new GitHubClientException(502)), "sha");
            final Map<String, Object> baseCommit = outbound.execute(() ->
                    client.getCommit(authorization, ACCEPT, USER_AGENT, API_VERSION, owner, repository, head));
            final String baseTree = string(baseCommit.get("tree") instanceof Map<?, ?> tree ? tree : Map.of(), "sha");
            final List<Map<String, Object>> entries = new ArrayList<>();
            request.files().forEach((path, content) -> entries.add(Map.of("path", "openspec/changes/" + name + "/" + path,
                    "mode", "100644", "type", "blob", "content", content)));
            final String tree = string(outbound.execute(() -> client.createTree(authorization, ACCEPT, USER_AGENT, API_VERSION,
                    owner, repository, Map.of("base_tree", baseTree, "tree", entries))), "sha");
            final String commit = string(outbound.execute(() -> client.createCommit(authorization, ACCEPT, USER_AGENT, API_VERSION,
                    owner, repository, Map.of("message", "docs(openspec): propose change " + name, "tree", tree, "parents", List.of(head)))), "sha");
            // A timeout on createRef can still have created the branch, so the cleanup covers it as well.
            try {
                outbound.execute(() -> client.createRef(authorization, ACCEPT, USER_AGENT, API_VERSION, owner, repository,
                        Map.of("ref", "refs/heads/specmorrow/" + name, "sha", commit)));
                final Map<String, Object> pr = outbound.execute(() -> client.createPullRequest(authorization, ACCEPT, USER_AGENT,
                        API_VERSION, owner, repository, Map.of("title", request.title(), "head", "specmorrow/" + name,
                                "base", request.defaultBranch(), "body", request.body(), "draft", false)));
                if (!(pr.get("number") instanceof Number number) || !(pr.get("html_url") instanceof String url)) {
                    throw new GitHubClientException(502);
                }
                return new Result(Status.OPENED, number.longValue(), url);
            } catch (final RuntimeException failure) {
                deleteBranch(authorization, owner, repository, name);
                throw failure;
            }
        } catch (final GitHubClientException refused) {
            if (refused.statusCode() == 403) {
                return new Result(Status.NOT_PERMITTED, 0, null);
            }
            throw refused;
        }
    }

    private boolean exists(final Supplier<?> lookup) {
        try {
            outbound.execute(lookup);
            return true;
        } catch (final GitHubClientException absent) {
            if (absent.statusCode() == 404) {
                return false;
            }
            throw absent;
        }
    }

    private void deleteBranch(final String authorization, final String owner, final String repository, final String name) {
        try {
            outbound.execute(() -> {
                client.deleteProposalBranch(authorization, ACCEPT, USER_AGENT, API_VERSION, owner, repository, name);
                return null;
            });
        } catch (final RuntimeException failed) {
            // The original failure is the one to report; an orphan branch makes the next try say "name in use".
            log.warn("Could not delete proposal branch specmorrow/{} of repository {}", name, repository);
        }
    }

    private static String string(final Map<?, ?> source, final String key) {
        if (source.get(key) instanceof String value && !value.isBlank()) {
            return value;
        }
        throw new GitHubClientException(502);
    }
}
