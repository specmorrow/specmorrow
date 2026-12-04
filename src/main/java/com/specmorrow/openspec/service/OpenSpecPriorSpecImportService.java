package com.specmorrow.openspec.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.specmorrow.infra.configuration.github.GitSourceCache;
import com.specmorrow.openspec.entity.OpenSpecSnapshotPriorSpec;
import com.specmorrow.openspec.entity.OpenSpecSnapshotPriorSpec.PriorSpec;
import com.specmorrow.openspec.repository.OpenSpecSnapshotPriorSpecRepository;
import com.specmorrow.project.entity.Project;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads, for each archived change, the baseline specs it was applied to: the files at the first parent of the
 * oldest commit that touched the archive folder (SP-O-0008, ADR sp-028). Best effort: failures yield no entry,
 * so the next sync retries them, and a sync never fails because of history. History is read from the
 * Git source cache (ADR sp-029 rule 7).
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class OpenSpecPriorSpecImportService {
    static final int MAX_ARCHIVES_PER_SYNC = 100;
    static final Duration BUDGET = Duration.ofSeconds(20);
    private static final int MAX_FILE_BYTES = 1_048_576;
    /** Archive key of a baseline spec as first committed (SP-RV-0050); a colon never appears in a change folder name. */
    public static final String INITIAL = ":initial";
    private static final Pattern BASELINE = Pattern.compile("^specs/.+/spec\\.md$");
    private static final Pattern ARCHIVED_DELTA =
            Pattern.compile("^((?:changes/)?archive/([^/]+))/specs/(.+)/spec\\.md$");
    // ADDED-only deltas need no before text, so they cost no history reads.
    private static final Pattern CHANGING_SECTION =
            Pattern.compile("^ {0,3}##\\s+(MODIFIED|REMOVED|RENAMED)\\b", Pattern.MULTILINE | Pattern.CASE_INSENSITIVE);
    private final GitSourceCache cache;
    private final OpenSpecSnapshotPriorSpecRepository priorSpecs;

    public List<PriorSpec> fetch(
            final Project project, final long repositoryId, final String appId, final long installationId,
            final String owner, final String repository, final String headSha,
            final List<OpenSpecImportService.ImportedFile> imported) {
        final Map<String, Archive> needed = needed(imported);
        final List<String> baselines = imported.stream().map(OpenSpecImportService.ImportedFile::path).filter(path -> BASELINE.matcher(path).matches()).sorted().toList();
        if (needed.isEmpty() && baselines.isEmpty()) {
            return List.of();
        }
        final Map<String, PriorSpec> known = new HashMap<>();
        for (final OpenSpecSnapshotPriorSpec prior : priorSpecs.findAllKnown(project, repositoryId)) {
            known.putIfAbsent(key(prior.getArchive(), prior.getPath()), prior.toPriorSpec());
        }
        final long startedAt = System.nanoTime();
        final long deadline = startedAt + BUDGET.toNanos();
        final List<PriorSpec> result = new ArrayList<>();
        final Map<String, List<String>> pending = new TreeMap<>();
        for (final Map.Entry<String, Archive> entry : needed.entrySet()) {
            final List<String> missing = new ArrayList<>();
            for (final String path : entry.getValue().paths()) {
                final PriorSpec reused = known.get(key(entry.getKey(), path));
                if (reused != null) {
                    result.add(reused);
                } else {
                    missing.add(path);
                }
            }
            if (!missing.isEmpty()) {
                pending.put(entry.getKey(), missing);
            }
        }
        final List<String> initialPending = new ArrayList<>();
        for (final String path : baselines) {
            final PriorSpec reused = known.get(key(INITIAL, path));
            if (reused != null) {
                result.add(reused);
            } else {
                initialPending.add(path);
            }
        }
        if (pending.isEmpty() && initialPending.isEmpty()) {
            return result;
        }
        final int[] read = {0};
        try {
            // History comes from the cache the baseline import just fetched (ADR sp-029 rule 7); no extra fetch.
            cache.read(new GitSourceCache.Scope(appId, installationId, repositoryId, owner, repository), git -> {
                for (final Map.Entry<String, List<String>> entry : pending.entrySet()) {
                    if (read[0] >= MAX_ARCHIVES_PER_SYNC || System.nanoTime() > deadline) {
                        break;
                    }
                    read[0]++;
                    try {
                        result.addAll(readHistory(git, headSha, entry.getKey(),
                                needed.get(entry.getKey()).folder(), entry.getValue()));
                    } catch (final RuntimeException failure) {
                        log.warn("Prior baseline read failed for archive {}: {}",
                                entry.getKey(), failure.getClass().getSimpleName());
                    }
                }
                for (final String path : initialPending) {
                    if (System.nanoTime() > deadline) {
                        break;
                    }
                    try {
                        result.add(readInitial(git, headSha, path));
                    } catch (final RuntimeException failure) {
                        log.warn("Initial spec read failed: {}", failure.getClass().getSimpleName());
                    }
                }
                return null;
            });
        } catch (final RuntimeException unavailable) {
            log.warn("Prior baseline history unavailable; archives retry next sync: {}",
                    unavailable.getClass().getSimpleName());
        }
        log.info("Prior baselines: archives={}, pending={}, entries={}, durationMs={}",
                needed.size(), pending.size(), result.size(), (System.nanoTime() - startedAt) / 1_000_000);
        return result;
    }

    private List<PriorSpec> readHistory(final GitSourceCache.Reader git, final String headSha,
            final String name, final String folder, final List<String> paths) {
        List<String> oldest = null;
        String root = "";
        // Stored paths drop the "openspec/" root, so the folder may sit under it in the repository.
        for (final String candidate : List.of("openspec/", "")) {
            final List<List<String>> commits = git.log(headSha, candidate + folder);
            if (!commits.isEmpty()) {
                oldest = commits.getLast();
                root = candidate;
                break;
            }
        }
        if (oldest == null || oldest.size() < 2) {
            return unavailable(name, paths);
        }
        final String parentSha = oldest.get(1);
        final List<String> names = new ArrayList<>();
        names.add(parentSha + ":" + root + folder);
        for (final String path : paths) {
            names.add(parentSha + ":" + root + path);
        }
        final List<Optional<GitSourceCache.GitObject>> found = git.objects(names, false, 0);
        // The folder already existing at the parent means rewritten history; a wrong "before" is worse than none.
        if (found.getFirst().isPresent()) {
            return unavailable(name, paths);
        }
        final List<String> readable = new ArrayList<>();
        long bytes = 0;
        for (int index = 0; index < paths.size(); index++) {
            final Optional<GitSourceCache.GitObject> object = found.get(index + 1);
            if (object.isPresent() && object.get().type().equals("blob") && object.get().size() <= MAX_FILE_BYTES) {
                readable.add(names.get(index + 1));
                bytes += object.get().size();
            }
        }
        final List<Optional<GitSourceCache.GitObject>> contents = git.objects(readable, true, bytes);
        final List<PriorSpec> result = new ArrayList<>();
        for (int index = 0; index < paths.size(); index++) {
            final int at = readable.indexOf(names.get(index + 1));
            final String content = at < 0 ? null : text(contents.get(at));
            result.add(content == null
                    ? PriorSpec.unavailable(name, paths.get(index))
                    : new PriorSpec(name, paths.get(index), true, content, sha256(content), parentSha));
        }
        return result;
    }

    /** The baseline spec as committed by the oldest commit touching it, following renames (SP-RV-0050). */
    private PriorSpec readInitial(final GitSourceCache.Reader git, final String headSha, final String path) {
        // Stored paths drop the "openspec/" root, so the file may sit under it in the repository.
        for (final String root : List.of("openspec/", "")) {
            final List<GitSourceCache.PathCommit> commits = git.history(headSha, root + path);
            if (commits.isEmpty()) {
                continue;
            }
            final GitSourceCache.PathCommit oldest = commits.getLast();
            final Optional<GitSourceCache.GitObject> object = git.objects(List.of(oldest.sha() + ":" + oldest.path()), false, 0).getFirst();
            if (object.isEmpty() || !object.get().type().equals("blob") || object.get().size() > MAX_FILE_BYTES) {
                return PriorSpec.unavailable(INITIAL, path);
            }
            final String content = text(git.objects(List.of(oldest.sha() + ":" + oldest.path()), true, object.get().size()).getFirst());
            return content == null ? PriorSpec.unavailable(INITIAL, path) : new PriorSpec(INITIAL, path, true, content, sha256(content), oldest.sha());
        }
        return PriorSpec.unavailable(INITIAL, path);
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

    static Map<String, Archive> needed(final List<OpenSpecImportService.ImportedFile> imported) {
        final Map<String, Archive> needed = new TreeMap<>();
        for (final OpenSpecImportService.ImportedFile file : imported) {
            final Matcher delta = ARCHIVED_DELTA.matcher(file.path());
            if (delta.matches() && CHANGING_SECTION.matcher(file.content()).find()) {
                needed.computeIfAbsent(delta.group(2), name -> new Archive(delta.group(1), new TreeSet<>()))
                        .paths().add("specs/" + delta.group(3) + "/spec.md");
            }
        }
        return needed;
    }

    private static List<PriorSpec> unavailable(final String name, final List<String> paths) {
        return paths.stream().map(path -> PriorSpec.unavailable(name, path)).toList();
    }

    private static String key(final String archive, final String path) {
        return archive + '\n' + path;
    }

    private static String sha256(final String content) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    record Archive(String folder, Set<String> paths) { }

}
