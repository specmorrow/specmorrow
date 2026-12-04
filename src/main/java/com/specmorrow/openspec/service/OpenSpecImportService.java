package com.specmorrow.openspec.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import com.specmorrow.infra.configuration.github.GitHubClientException;
import com.specmorrow.infra.configuration.github.GitHubRepositoryReadService;
import com.specmorrow.infra.configuration.github.GitSourceCache;
import com.specmorrow.infra.configuration.github.GitSourceLimitException;
import com.specmorrow.openspec.exception.InvalidOpenSpecImportException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class OpenSpecImportService {
    private static final int MAX_FILES = 1_000;
    private static final int MAX_FILE_BYTES = 1_048_576;
    private static final int MAX_TOTAL_BYTES = 20_971_520;
    private static final Pattern SHA = Pattern.compile("[0-9a-fA-F]{40,64}");
    private final GitSourceCache cache;

    /** Fetches the default branch once, then imports the verified head commit (ADR sp-029 rules 3 and 6). */
    public List<ImportedFile> fetch(
            final String appId, final long installationId, final GitHubRepositoryReadService.RepositoryHead head) {
        final GitSourceCache.Scope scope = new GitSourceCache.Scope(
                appId, installationId, head.repositoryId(), head.owner(), head.repository());
        log.info("Fetching Git source for OpenSpec import: repository={}/{}", head.owner(), head.repository());
        limited(() -> {
            cache.fetch(scope, List.of("refs/heads/" + head.defaultBranch()));
            return null;
        });
        return read(scope, head.headSha(), path -> true, () -> { }, false);
    }

    /** Imports recognized files of an already fetched commit from the scope's Git cache. */
    public List<ImportedFile> read(
            final GitSourceCache.Scope scope, final String commitSha,
            final Predicate<String> selected, final Runnable deadline, final boolean allowEmpty) {
        deadline.run();
        if (!SHA.matcher(commitSha).matches()) {
            throw new InvalidOpenSpecImportException("GitHub returned an invalid commit SHA");
        }
        return limited(() -> cache.read(scope, git -> read(git, scope, commitSha, selected, deadline, allowEmpty)));
    }

    private List<ImportedFile> read(
            final GitSourceCache.Reader git, final GitSourceCache.Scope scope, final String commitSha,
            final Predicate<String> selected, final Runnable deadline, final boolean allowEmpty) {
        final long startedAt = System.nanoTime();
        log.info("Starting OpenSpec import: repository={}/{}, commit={}",
                scope.owner(), scope.repository(), commitSha.substring(0, 12));
        if (!git.hasCommit(commitSha)) {
            // The verified head is not reachable from what was fetched (moved or rewritten); keep the last import.
            throw new GitHubClientException(404);
        }
        final List<GitSourceCache.TreeEntry> tree = git.tree(commitSha);
        log.info("Git tree loaded for OpenSpec import: entries={}", tree.size());
        final List<Recognized> recognized = new ArrayList<>();
        for (final GitSourceCache.TreeEntry entry : tree) {
            final String path = path(entry.rawPath());
            if (!relevant(path) || !selected.test(normalize(path))) {
                continue;
            }
            if (!entry.regularFile()) {
                throw new InvalidOpenSpecImportException("Repository contains an OpenSpec symlink or submodule");
            }
            recognized.add(new Recognized(path, entry));
        }
        if (recognized.isEmpty() && !allowEmpty) {
            log.warn("OpenSpec import found no recognized files in the Git tree");
            throw new InvalidOpenSpecImportException("No usable OpenSpec content was found");
        }
        log.info("OpenSpec import selected {} files", recognized.size());
        if (recognized.size() > MAX_FILES) {
            throw new InvalidOpenSpecImportException("OpenSpec import exceeds 1,000 files");
        }
        long total = 0;
        for (final Recognized file : recognized) {
            if (file.entry().size() > MAX_FILE_BYTES) {
                throw new InvalidOpenSpecImportException("An OpenSpec file exceeds 1 MiB");
            }
            total += file.entry().size();
        }
        if (total > MAX_TOTAL_BYTES) {
            throw new InvalidOpenSpecImportException("OpenSpec import exceeds 20 MiB");
        }
        deadline.run();
        final List<Optional<GitSourceCache.GitObject>> blobs = git.objects(
                recognized.stream().map(file -> file.entry().objectSha()).toList(), true, total);
        final Map<String, ImportedFile> files = new HashMap<>();
        for (int index = 0; index < recognized.size(); index++) {
            final String rawPath = recognized.get(index).path();
            final byte[] bytes = blobs.get(index)
                    .filter(blob -> blob.type().equals("blob"))
                    .map(GitSourceCache.GitObject::content)
                    .orElseThrow(() -> new InvalidOpenSpecImportException("Git returned an unreadable OpenSpec file"));
            if (bytes.length != recognized.get(index).entry().size()) {
                throw new InvalidOpenSpecImportException("Git returned an incomplete OpenSpec file");
            }
            final String normalized = normalize(rawPath);
            if (normalized.startsWith("/")
                    || normalized.contains("\\")
                    || Arrays.stream(normalized.split("/", -1))
                            .anyMatch(part -> part.isBlank() || part.equals(".") || part.equals(".."))) {
                throw new InvalidOpenSpecImportException("Repository contains an invalid OpenSpec path");
            }
            final String text = new String(bytes, StandardCharsets.UTF_8);
            if (text.isBlank()) {
                throw new InvalidOpenSpecImportException("An OpenSpec file is empty");
            }
            if (!Arrays.equals(text.getBytes(StandardCharsets.UTF_8), bytes)) {
                throw new InvalidOpenSpecImportException("An OpenSpec file is not valid UTF-8");
            }
            final ImportedFile previous = files.putIfAbsent(normalized,
                    new ImportedFile(normalized, text, sha256(bytes), archived(normalized)));
            if (previous != null) {
                throw new InvalidOpenSpecImportException("Repository contains conflicting OpenSpec paths");
            }
        }
        final List<ImportedFile> imported = files.values().stream()
                .sorted(Comparator.comparing(ImportedFile::path)).toList();
        log.info("OpenSpec import completed: repository={}/{}, commit={}, files={}, bytes={}, durationMs={}",
                scope.owner(), scope.repository(), commitSha.substring(0, 12), imported.size(), total,
                (System.nanoTime() - startedAt) / 1_000_000);
        return imported;
    }

    /** Git paths are bytes; one that is not valid UTF-8 can only be an invalid OpenSpec path if it is recognized. */
    private String path(final byte[] raw) {
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(raw)).toString();
        } catch (final java.nio.charset.CharacterCodingException invalid) {
            final String lenient = new String(raw, StandardCharsets.UTF_8);
            if (relevant(lenient)) {
                throw new InvalidOpenSpecImportException("Repository contains an invalid OpenSpec path");
            }
            return lenient;
        }
    }

    private static <T> T limited(final java.util.function.Supplier<T> action) {
        try {
            return action.get();
        } catch (final GitSourceLimitException limit) {
            throw new InvalidOpenSpecImportException(limit.getMessage());
        }
    }

    private boolean relevant(final String p) {
        return (p.startsWith("openspec/specs/") || p.startsWith("specs/")) && p.endsWith("/spec.md")
                || inRoot(p, "openspec/changes/") && p.endsWith(".md")
                || inRoot(p, "openspec/archive/") && p.endsWith(".md")
                || inRoot(p, "changes/") && p.endsWith(".md")
                || inRoot(p, "archive/") && p.endsWith(".md");
    }

    private boolean inRoot(final String p, final String root) {
        return p.startsWith(root) && p.length() > root.length();
    }

    private String normalize(final String p) {
        return p.startsWith("openspec/") ? p.substring("openspec/".length()) : p;
    }

    private boolean archived(final String p) {
        return p.startsWith("archive/") || p.startsWith("changes/archive/");
    }

    public static String contentHash(final List<ImportedFile> files) {
        final StringBuilder value = new StringBuilder();
        files.forEach(
                file ->
                        value.append(file.path())
                                .append('\n')
                                .append(file.contentHash())
                                .append('\n')
                                .append(file.archived())
                                .append('\n'));
        try {
            return HexFormat.of()
                    .formatHex(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(value.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private String sha256(final byte[] data) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private record Recognized(String path, GitSourceCache.TreeEntry entry) { }

    public record ImportedFile(String path, String content, String contentHash, boolean archived) { }
}
