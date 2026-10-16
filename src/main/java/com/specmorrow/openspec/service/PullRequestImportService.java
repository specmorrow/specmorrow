package com.specmorrow.openspec.service;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.specmorrow.dto.ChangePullRequestDto;
import com.specmorrow.dto.OpenSpecSnapshotFileDto;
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
        final String auth = "Bearer " + tokens.token(binding.getAppId(), binding.getInstallationId());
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
                final Set<String> directories = directories(binding, auth, number, deadline);
                if (!directories.isEmpty()) {
                    candidates.add(new Candidate(number, string(map(pr, "head"), "sha"), directories));
                }
            }
            if (prs.size() < 100) {
                break;
            }
        }
        if (!candidates.isEmpty()) {
            final GitSourceCache.Scope scope = new GitSourceCache.Scope(binding.getAppId(), binding.getInstallationId(),
                    binding.getRepositoryId(), binding.getOwner(), binding.getRepository());
            // One fetch of the base repository's PR head refs per sync; never an arbitrary fork URL (ADR sp-029 rule 3).
            deadline.run();
            try {
                cache.fetch(scope, candidates.stream().map(Candidate::ref).toList());
            } catch (final GitSourceLimitException limit) {
                throw new InvalidOpenSpecImportException(limit.getMessage());
            }
            for (final Candidate candidate : candidates) {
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
            }
        }
        for (final ChangePullRequestDto old : previous) {
            if (!seen.contains(old.getNumber())) {
                deadline.run();
                final Map<String, Object> detail = detail(binding, auth, old.getNumber());
                if ("open".equals(detail.get("state"))) {
                    throw new InvalidOpenSpecImportException("GitHub returned incomplete PR enumeration; retry discovery");
                }
                final boolean merged = Boolean.TRUE.equals(detail.get("merged"));
                final ChangePullRequestDto last = merged && !old.getHeadSha().equals(map(detail, "head").get("sha"))
                        ? mergedHead(binding, auth, detail, deadline) : old;
                result.add(last.toBuilder().mergeCommitSha(merged && detail.get("merge_commit_sha") instanceof String sha ? sha : null)
                        .baseRef(string(map(detail, "base"), "ref")).state(merged ? ChangePullRequestDto.StateEnum.MERGED : ChangePullRequestDto.StateEnum.CLOSED)
                        .updatedAt(OffsetDateTime.parse(string(detail, "updated_at")).toInstant()).build());
            }
        }
        return result;
    }

    /** A PR can archive its change and merge between two discovery runs (SP-RV-0062). */
    private ChangePullRequestDto mergedHead(final GitHubRepositoryBinding binding, final String auth, final Map<String, Object> detail, final Runnable deadline) {
        final ChangePullRequestDto pr = metadata(binding, detail);
        final Candidate candidate = new Candidate(pr.getNumber(), pr.getHeadSha(), directories(binding, auth, pr.getNumber(), deadline));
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

    private record Candidate(long number, String headSha, Set<String> directories) {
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
