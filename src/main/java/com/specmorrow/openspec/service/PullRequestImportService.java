package com.specmorrow.openspec.service;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.specmorrow.dto.ChangePullRequestDto;
import com.specmorrow.dto.OpenSpecSnapshotFileDto;
import com.specmorrow.infra.configuration.github.GitHubClientException;
import com.specmorrow.infra.configuration.github.GitHubFeignClient;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.infra.configuration.github.GitHubOutboundCallService;
import com.specmorrow.infra.configuration.github.GitSourceCache;
import com.specmorrow.infra.configuration.github.GitSourceLimitException;
import com.specmorrow.openspec.entity.GitHubRepositoryBinding;
import com.specmorrow.openspec.exception.InvalidOpenSpecImportException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class PullRequestImportService {
    private static final String ACCEPT = "application/vnd.github+json";
    private static final String AGENT = "SpecMorrow";
    private static final String VERSION = "2022-11-28";
    private static final Pattern CHANGE = Pattern.compile("^(?:openspec/)?(changes/(?:archive/[^/]+|(?!archive/)[^/]+))/.+\\.md$");
    private final GitHubFeignClient client;
    private final GitHubInstallationTokenService tokens;
    private final GitHubOutboundCallService outbound;
    private final OpenSpecImportService importer;
    private final GitSourceCache cache;
    private final com.specmorrow.openspec.mapper.PullRequestMapper mapper;

    public List<ChangePullRequestDto> fetch(final GitHubRepositoryBinding binding,
            final List<ChangePullRequestDto> previous, final Runnable deadline) {
        final String auth = "Bearer " + tokens.token(binding.getAppId(), binding.getInstallationId(), binding.getRepository(),
                GitHubInstallationTokenService.Purpose.READ_PULL_REQUESTS);
        final Map<Long, ChangePullRequestDto> saved = new LinkedHashMap<>();
        previous.forEach(pr -> saved.putIfAbsent(pr.getNumber(), pr));
        final List<ChangePullRequestDto> result = new ArrayList<>();
        final Set<Long> seen = new HashSet<>();
        final List<Candidate> candidates = new ArrayList<>();
        for (int page = 1; ; page++) {
            deadline.run();
            final int current = page;
            final List<Map<String, Object>> prs = outbound.execute(() -> client.listPullRequests(auth, ACCEPT, AGENT,
                    VERSION, binding.getOwner(), binding.getRepository(), "open", 100, current));
            for (final Map<String, Object> pr : prs) {
                deadline.run();
                final long number = number(pr, "number");
                if (!seen.add(number)) {
                    throw new InvalidOpenSpecImportException("GitHub returned inconsistent PR pagination; retry discovery");
                }
                try {
                    final Set<String> directories = directories(binding, auth, number, deadline);
                    if (!directories.isEmpty()) {
                        candidates.add(new Candidate(number, string(map(pr, "head"), "sha"), directories, pr));
                    }
                } catch (final InvalidOpenSpecImportException | GitHubClientException failure) {
                    result.add(failed(binding, pr, saved.get(number), failure, deadline));
                }
            }
            if (prs.size() < 100) {
                break;
            }
        }
        if (!candidates.isEmpty()) {
            final GitSourceCache.Scope scope = new GitSourceCache.Scope(binding.getAppId(), binding.getInstallationId(),
                    binding.getRepositoryId(), binding.getOwner(), binding.getRepository());
            for (final Candidate candidate : fetchHeads(scope, candidates, deadline)) {
                try {
                    candidate.fetchFailure().ifPresent(failure -> {
                        throw failure;
                    });
                    deadline.run();
                    final List<OpenSpecSnapshotFileDto> files = readHead(scope, candidate, deadline);
                    deadline.run();
                    final Map<String, Object> verified = detail(binding, auth, candidate.number());
                    if (number(verified, "number") != candidate.number() || !"open".equals(verified.get("state"))
                            || !candidate.headSha().equals(map(verified, "head").get("sha"))) {
                        throw new InvalidOpenSpecImportException("A PR changed during discovery; retry synchronization");
                    }
                    if (!files.isEmpty()) {
                        result.add(metadata(binding, verified).files(files));
                    }
                } catch (final InvalidOpenSpecImportException | GitHubClientException failure) {
                    result.add(failed(binding, candidate.listed(), saved.get(candidate.number()), failure, deadline));
                }
            }
        }
        for (final ChangePullRequestDto old : saved.values()) {
            if (seen.contains(old.getNumber())) {
                continue;
            }
            // A closed or merged PR is settled: its final state was recorded once (SP-O-0012).
            if (old.getState() != ChangePullRequestDto.StateEnum.OPEN) {
                result.add(old);
                continue;
            }
            deadline.run();
            final Map<String, Object> detail = detail(binding, auth, old.getNumber());
            if ("open".equals(detail.get("state"))) {
                throw new InvalidOpenSpecImportException("GitHub returned incomplete PR enumeration; retry discovery");
            }
            final boolean merged = Boolean.TRUE.equals(detail.get("merged"));
            try {
                final ChangePullRequestDto last = merged && !old.getHeadSha().equals(map(detail, "head").get("sha"))
                        ? mergedHead(binding, auth, detail, deadline) : old;
                result.add(last.toBuilder().error(null).mergeCommitSha(merged && detail.get("merge_commit_sha") instanceof String sha ? sha : null)
                        .baseRef(string(map(detail, "base"), "ref")).state(merged ? ChangePullRequestDto.StateEnum.MERGED : ChangePullRequestDto.StateEnum.CLOSED)
                        .updatedAt(OffsetDateTime.parse(string(detail, "updated_at")).toInstant()).build());
            } catch (final InvalidOpenSpecImportException | GitHubClientException failure) {
                deadline.run();
                // Stays open, so the next synchronization settles it again.
                result.add(old.toBuilder().error(reason(failure)).build());
            }
        }
        return result;
    }

    /** One Git fetch for all heads; when it fails, one per head, so only the failing PR is marked. */
    private List<Candidate> fetchHeads(final GitSourceCache.Scope scope, final List<Candidate> candidates, final Runnable deadline) {
        // Only base-repository PR head refs; never an arbitrary fork URL (ADR sp-029 rule 3).
        deadline.run();
        try {
            cache.fetch(scope, candidates.stream().map(Candidate::ref).toList());
            return candidates;
        } catch (final GitSourceLimitException limit) {
            throw new InvalidOpenSpecImportException(limit.getMessage());
        } catch (final GitHubClientException batchFailure) {
            final List<Candidate> result = new ArrayList<>();
            for (final Candidate candidate : candidates) {
                deadline.run();
                try {
                    cache.fetch(scope, List.of(candidate.ref()));
                    result.add(candidate);
                } catch (final GitSourceLimitException limit) {
                    throw new InvalidOpenSpecImportException(limit.getMessage());
                } catch (final GitHubClientException failure) {
                    result.add(candidate.failedWith(failure));
                }
            }
            return result;
        }
    }

    /** The PR's last saved entry with the error, or, without one, the PR without files (SP-O-0012). */
    private ChangePullRequestDto failed(final GitHubRepositoryBinding binding, final Map<String, Object> listed,
            final ChangePullRequestDto saved, final RuntimeException failure, final Runnable deadline) {
        // The time budget also throws InvalidOpenSpecImportException; it ends the whole sync.
        deadline.run();
        return saved != null ? saved.toBuilder().error(reason(failure)).build()
                : metadata(binding, listed).files(List.of()).error(reason(failure));
    }

    private String reason(final RuntimeException failure) {
        if (failure instanceof GitHubClientException rejected) {
            return "GitHub could not read this PR or its head (HTTP " + rejected.statusCode() + ").";
        }
        return ((InvalidOpenSpecImportException) failure).getReason();
    }

    /** A PR can archive its change and merge between two discovery runs (SP-RV-0062). */
    private ChangePullRequestDto mergedHead(final GitHubRepositoryBinding binding, final String auth, final Map<String, Object> detail, final Runnable deadline) {
        final ChangePullRequestDto pr = metadata(binding, detail);
        final Candidate candidate = new Candidate(pr.getNumber(), pr.getHeadSha(), directories(binding, auth, pr.getNumber(), deadline), detail);
        final GitSourceCache.Scope scope = new GitSourceCache.Scope(binding.getAppId(), binding.getInstallationId(),
                binding.getRepositoryId(), binding.getOwner(), binding.getRepository());
        cache.fetch(scope, List.of(candidate.ref()));
        return pr.files(readHead(scope, candidate, deadline));
    }

    private List<OpenSpecSnapshotFileDto> readHead(final GitSourceCache.Scope scope, final Candidate candidate, final Runnable deadline) {
        if (cache.read(scope, git -> git.fetched(candidate.ref())).filter(candidate.headSha()::equals).isEmpty()) {
            throw new InvalidOpenSpecImportException("A PR changed during discovery; retry synchronization");
        }
        return importer.read(scope, candidate.headSha(),
                path -> candidate.directories().stream().anyMatch(dir -> path.startsWith(dir + "/")), deadline, true)
                .stream().map(mapper::file).toList();
    }

    private Set<String> directories(final GitHubRepositoryBinding binding, final String auth, final long number, final Runnable deadline) {
        final Set<String> result = new HashSet<>();
        int count = 0;
        for (int page = 1; ; page++) {
            deadline.run();
            final int current = page;
            final List<Map<String, Object>> files = outbound.execute(() -> client.listPullRequestFiles(auth, ACCEPT, AGENT,
                    VERSION, binding.getOwner(), binding.getRepository(), number, 100, current));
            count += files.size();
            if (count >= 3000) {
                throw new InvalidOpenSpecImportException("GitHub PR changed-file limit prevents a complete import");
            }
            for (final Map<String, Object> file : files) {
                for (final String key : List.of("filename", "previous_filename")) {
                    if (file.get(key) instanceof String path) {
                        final Matcher match = CHANGE.matcher(path);
                        if (match.matches()) {
                            result.add(match.group(1));
                        }
                    }
                }
            }
            if (files.size() < 100) {
                return result;
            }
        }
    }

    private Map<String, Object> detail(final GitHubRepositoryBinding binding, final String auth, final long number) {
        return outbound.execute(() -> client.getPullRequest(auth, ACCEPT, AGENT, VERSION, binding.getOwner(), binding.getRepository(), number));
    }

    private ChangePullRequestDto metadata(final GitHubRepositoryBinding binding, final Map<String, Object> pr) {
        final Map<?, ?> head = map(pr, "head");
        final URI url = URI.create(string(pr, "html_url"));
        if (!"https".equals(url.getScheme()) || !"github.com".equals(url.getHost()) || url.getUserInfo() != null) {
            throw new InvalidOpenSpecImportException("GitHub returned an invalid PR URL");
        }
        return new ChangePullRequestDto().number(number(pr, "number")).title(string(pr, "title"))
                .url(url.toString()).draft(Boolean.TRUE.equals(pr.get("draft")))
                .state("open".equals(pr.get("state")) ? ChangePullRequestDto.StateEnum.OPEN
                        : Boolean.TRUE.equals(pr.get("merged")) ? ChangePullRequestDto.StateEnum.MERGED : ChangePullRequestDto.StateEnum.CLOSED)
                .headSha(string(head, "sha")).headRef(string(head, "ref")).baseRef(string(map(pr, "base"), "ref"))
                .repositoryId(binding.getRepositoryId()).headRepositoryId(number(map(head, "repo"), "id"))
                .updatedAt(OffsetDateTime.parse(string(pr, "updated_at")).toInstant());
    }

    private record Candidate(long number, String headSha, Set<String> directories, Map<String, Object> listed,
            Optional<GitHubClientException> fetchFailure) {
        Candidate(final long number, final String headSha, final Set<String> directories, final Map<String, Object> listed) {
            this(number, headSha, directories, listed, Optional.empty());
        }

        Candidate failedWith(final GitHubClientException failure) {
            return new Candidate(number, headSha, directories, listed, Optional.of(failure));
        }

        String ref() {
            return "refs/pull/" + number + "/head";
        }
    }

    private long number(final Map<?, ?> source, final String key) {
        if (!(source.get(key) instanceof Number value) || value.longValue() <= 0 || value.doubleValue() != value.longValue()) {
            throw new InvalidOpenSpecImportException("GitHub returned an invalid PR identifier");
        }
        return value.longValue();
    }

    private Map<?, ?> map(final Map<?, ?> source, final String key) {
        if (!(source.get(key) instanceof Map<?, ?> value)) {
            throw new InvalidOpenSpecImportException("GitHub returned incomplete PR metadata or an inaccessible head");
        }
        return value;
    }

    private String string(final Map<?, ?> source, final String key) {
        if (!(source.get(key) instanceof String value) || value.isBlank()) {
            throw new InvalidOpenSpecImportException("GitHub returned incomplete PR metadata");
        }
        return value;
    }
}
