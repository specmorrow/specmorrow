package com.specmorrow.openspec.service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.specmorrow.infra.configuration.github.GitSourceCache;
import com.specmorrow.openspec.entity.GitHubRepositoryBinding;
import com.specmorrow.openspec.repository.GitHubRepositoryBindingRepository;
import com.specmorrow.project.entity.Project;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** Earlier versions of baseline spec files from the Git source cache, for the decision import (SP-RV-0027, ADR sp-031). */
@Service
@RequiredArgsConstructor
@Slf4j
public class SpecFileHistory {
    static final int MAX_VERSIONS = 50;
    static final int MAX_FILES = 200;
    static final Duration BUDGET = Duration.ofSeconds(20);
    private static final int MAX_FILE_BYTES = 1_048_576;
    private final GitSourceCache cache;
    private final GitHubRepositoryBindingRepository bindings;

    /**
     * A first-parent step of a spec file's history: the merge or direct commit, its pull request when the subject names
     * one, the file's text after it, and the change folders it touched, relative to the OpenSpec root.
     */
    public record Step(String sha, Instant committedAt, Long pullRequest, String content, Set<String> changes) { }

    /** Steps newest first; {@code complete} is false when the history was cut at {@link #MAX_VERSIONS} or not read. */
    public record Mainline(List<Step> steps, boolean complete) { }

    private static final Pattern PULL_REQUEST = Pattern.compile("^Merge pull request #(\\d+)");
    private static final Pattern CHANGE_FOLDER = Pattern.compile("^(changes/(?:archive/)?[^/]+)/");

    /**
     * The first-parent history of {@code path} reachable from {@code commitSha}, following renames (SP-RV-0047). Reads
     * only what the cache already holds; an unavailable cache gives an incomplete, empty history.
     */
    public Mainline mainline(final Project project, final long repositoryId, final String commitSha, final String path) {
        final Optional<GitHubRepositoryBinding> binding = bindings.findByProjectAndDeletedAtAfter(project, Instant.now());
        if (binding.isEmpty() || binding.get().getRepositoryId() != repositoryId) {
            return new Mainline(List.of(), false);
        }
        try {
            return cache.read(new GitSourceCache.Scope(binding.get().getAppId(), binding.get().getInstallationId(), repositoryId,
                    binding.get().getOwner(), binding.get().getRepository()), git -> mainline(git, commitSha, path));
        } catch (final RuntimeException unavailable) {
            log.warn("Spec history unavailable: {}", unavailable.getClass().getSimpleName());
            return new Mainline(List.of(), false);
        }
    }

    private static Mainline mainline(final GitSourceCache.Reader git, final String commitSha, final String path) {
        // Stored paths drop the "openspec/" root, so the file may sit under it in the repository.
        for (final String root : List.of("openspec/", "")) {
            final List<GitSourceCache.MainlineCommit> all = git.mainline(commitSha, root + path);
            if (all.isEmpty()) {
                continue;
            }
            final List<GitSourceCache.MainlineCommit> commits = all.stream().limit(MAX_VERSIONS).toList();
            final List<Optional<GitSourceCache.GitObject>> contents = git.objects(commits.stream()
                    .map(commit -> commit.sha() + ":" + commit.path()).toList(), true, (long) MAX_FILE_BYTES * commits.size());
            final Map<String, List<String>> changed = git.changedPaths(commits.stream().map(GitSourceCache.MainlineCommit::sha).toList());
            final List<Step> steps = new ArrayList<>();
            for (int index = 0; index < commits.size(); index++) {
                final GitSourceCache.MainlineCommit commit = commits.get(index);
                final Matcher pullRequest = PULL_REQUEST.matcher(commit.subject());
                final Set<String> changes = new TreeSet<>();
                for (final String file : changed.getOrDefault(commit.sha(), List.of())) {
                    final Matcher folder = CHANGE_FOLDER.matcher(file.startsWith(root) ? file.substring(root.length()) : file);
                    if (folder.find()) {
                        changes.add(folder.group(1));
                    }
                }
                // A deleted file has no text; it ends the run of any version.
                steps.add(new Step(commit.sha(), commit.committedAt(), pullRequest.find() ? Long.valueOf(pullRequest.group(1)) : null,
                        Objects.requireNonNullElse(text(contents.get(index)), ""), changes));
            }
            return new Mainline(steps, all.size() <= MAX_VERSIONS);
        }
        return new Mainline(List.of(), false);
    }

    /** A version of a spec file and when it was committed. */
    public record Version(Instant committedAt, String content) { }

    /**
     * The versions of each path at the commits that touched it, newest first, reachable from {@code commitSha} and
     * following renames. A path missing from the result was not read within the limits; callers treat it as no match.
     * Reads only what the cache already holds: no fetch.
     */
    public Map<String, List<Version>> versions(final Project project, final long repositoryId, final String commitSha,
            final Collection<String> paths) {
        final Map<String, List<Version>> result = new LinkedHashMap<>();
        final Optional<GitHubRepositoryBinding> binding = bindings.findByProjectAndDeletedAtAfter(project, Instant.now());
        if (binding.isEmpty() || binding.get().getRepositoryId() != repositoryId || paths.isEmpty()) {
            return result;
        }
        final long deadline = System.nanoTime() + BUDGET.toNanos();
        try {
            cache.read(new GitSourceCache.Scope(binding.get().getAppId(), binding.get().getInstallationId(), repositoryId,
                    binding.get().getOwner(), binding.get().getRepository()), git -> readAll(git, commitSha, paths, deadline, result));
        } catch (final RuntimeException unavailable) {
            log.warn("Spec history unavailable: {}", unavailable.getClass().getSimpleName());
        }
        return result;
    }

    private static Void readAll(final GitSourceCache.Reader git, final String commitSha, final Collection<String> paths,
            final long deadline, final Map<String, List<Version>> result) {
        for (final String path : paths) {
            if (result.size() >= MAX_FILES || System.nanoTime() > deadline) {
                break;
            }
            try {
                result.put(path, read(git, commitSha, path));
            } catch (final RuntimeException failure) {
                log.warn("Spec history read failed: {}", failure.getClass().getSimpleName());
            }
        }
        return null;
    }

    private static List<Version> read(final GitSourceCache.Reader git, final String commitSha, final String path) {
        // Stored paths drop the "openspec/" root, so the file may sit under it in the repository.
        for (final String root : List.of("openspec/", "")) {
            final List<GitSourceCache.PathCommit> commits = git.history(commitSha, root + path).stream().limit(MAX_VERSIONS).toList();
            if (commits.isEmpty()) {
                continue;
            }
            final List<Optional<GitSourceCache.GitObject>> found = git.objects(commits.stream().map(SpecFileHistory::name).toList(), false, 0);
            final List<GitSourceCache.PathCommit> readable = new ArrayList<>();
            long bytes = 0;
            for (int index = 0; index < commits.size(); index++) {
                final Optional<GitSourceCache.GitObject> object = found.get(index);
                if (object.isPresent() && object.get().type().equals("blob") && object.get().size() <= MAX_FILE_BYTES) {
                    readable.add(commits.get(index));
                    bytes += object.get().size();
                }
            }
            final List<Optional<GitSourceCache.GitObject>> contents = git.objects(readable.stream().map(SpecFileHistory::name).toList(), true, bytes);
            final List<Version> versions = new ArrayList<>();
            for (int index = 0; index < readable.size(); index++) {
                final String text = text(contents.get(index));
                if (text != null) {
                    versions.add(new Version(readable.get(index).committedAt(), text));
                }
            }
            return versions;
        }
        return List.of();
    }

    private static String name(final GitSourceCache.PathCommit commit) {
        return commit.sha() + ":" + commit.path();
    }

    /** UTF-8 text of a blob; null when absent, empty, or not valid text. */
    private static String text(final Optional<GitSourceCache.GitObject> object) {
        if (object.isEmpty() || object.get().content() == null) {
            return null;
        }
        final byte[] bytes = object.get().content();
        final String text = new String(bytes, StandardCharsets.UTF_8);
        return text.isBlank() || !Arrays.equals(text.getBytes(StandardCharsets.UTF_8), bytes) ? null : text;
    }
}
