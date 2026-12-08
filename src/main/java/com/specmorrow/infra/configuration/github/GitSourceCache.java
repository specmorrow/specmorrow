package com.specmorrow.infra.configuration.github;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.specmorrow.infra.configuration.github.GitCommand.Failure;
import com.specmorrow.infra.configuration.github.GitCommand.GitCommandException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Private, disposable bare Git caches, one per App, installation and immutable repository ID on this instance
 * (ADR sp-029). Fetch, read and eviction of one cache are serialized; the database stays the only read path for
 * saved content, so losing a cache only costs the next synchronization a fresh clone.
 */
@Service
@Slf4j
public class GitSourceCache {
    private static final Pattern APP_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_.-]{1,100}");
    private static final Pattern SHA = Pattern.compile("[0-9a-f]{40}|[0-9a-f]{64}");
    private static final Pattern REF = Pattern.compile("refs/(heads/[^\\s:*?\\[\\\\^~]+|pull/[0-9]{1,10}/head)");
    private static final String LOCAL_PREFIX = "refs/source/";
    private static final long MAX_READ_BYTES = 64L * 1024 * 1024;
    private final GitSourceProperties properties;
    private final GitHubInstallationTokenService tokens;
    private final Semaphore fetchSlots;
    private final Map<Path, ReentrantLock> locks = new ConcurrentHashMap<>();

    public GitSourceCache(final GitSourceProperties properties, final GitHubInstallationTokenService tokens) {
        this.properties = properties;
        this.tokens = tokens;
        this.fetchSlots = new Semaphore(properties.maxConcurrentFetches(), true);
    }

    /**
     * Fetches {@code refs} (full history, no tags) into the scope's cache with a fresh installation token. The first
     * clone is built in a temporary directory and published atomically only after it succeeds.
     */
    public void fetch(final Scope scope, final Collection<String> refs) {
        final List<String> refspecs = new ArrayList<>();
        for (final String ref : refs) {
            if (!REF.matcher(ref).matches() || ref.contains("..") || ref.endsWith("/") || ref.endsWith(".lock")) {
                throw new GitHubClientException(502);
            }
            refspecs.add("+" + ref + ":" + LOCAL_PREFIX + ref.substring("refs/".length()));
        }
        if (refspecs.isEmpty()) {
            return;
        }
        final String token = tokens.token(scope.appId(), scope.installationId(), scope.repository(),
                GitHubInstallationTokenService.Purpose.READ_CONTENTS);
        acquireFetchSlot();
        try {
            locked(scope, directory -> {
                final boolean fresh = !Files.isDirectory(directory);
                final Path target = fresh
                        ? directory.resolveSibling(directory.getFileName() + ".tmp-" + UUID.randomUUID())
                        : directory;
                final long others = totalSize() - (fresh ? 0 : size(directory));
                // shortcut: size is polled every 200 ms, so a fetch can overshoot by one poll of transfer; switch to an
                // OS/filesystem quota on the cache root once the deployment provides one (sp-029 rule 8).
                final BooleanSupplier overLimit = () -> {
                    final long own = size(target);
                    return own > properties.maxCacheSize().toBytes() || own + others > properties.maxTotalSize().toBytes();
                };
                final long startedAt = System.nanoTime();
                try {
                    if (fresh) {
                        Files.createDirectories(target);
                        git(target, Map.of(), List.of("init", "--bare", "--quiet", "--template="), null, overLimit);
                    }
                    final List<String> arguments = new ArrayList<>(List.of("fetch", "--quiet", "--no-tags",
                            "--no-recurse-submodules", "--no-write-fetch-head", remote(scope)));
                    arguments.addAll(refspecs);
                    git(target, credential(token), arguments, null, overLimit);
                    if (fresh) {
                        Files.move(target, directory, StandardCopyOption.ATOMIC_MOVE);
                    }
                    touch(directory);
                    log.info("Git source fetched: repositoryId={}, refs={}, fresh={}, bytes={}, durationMs={}",
                            scope.repositoryId(), refspecs.size(), fresh, size(directory),
                            (System.nanoTime() - startedAt) / 1_000_000);
                } catch (final IOException failure) {
                    throw new UncheckedIOException(failure);
                } finally {
                    if (fresh) {
                        delete(target);
                    }
                }
                return null;
            });
        } finally {
            fetchSlots.release();
        }
    }

    /** Runs {@code reader} against the scope's cache under its lock; fails when the cache is missing. */
    public <T> T read(final Scope scope, final Function<Reader, T> reader) {
        return locked(scope, directory -> {
            if (!Files.isDirectory(directory)) {
                throw new GitHubClientException(404);
            }
            touch(directory);
            return reader.apply(new Reader(directory));
        });
    }

    /**
     * Removes caches idle for longer than the retention unless {@code referenced} still names their scope, and
     * leftover temporary clones. A cache that is in use is skipped rather than waited for.
     */
    public int evictIdle(final Set<Scope> referenced) {
        final Set<Path> keep = new java.util.HashSet<>();
        referenced.forEach(scope -> keep.add(directory(scope)));
        final Instant cutoff = Instant.now().minus(properties.idleRetention());
        final Instant staleTemporary = Instant.now().minus(properties.timeout().multipliedBy(2));
        int removed = 0;
        if (!Files.isDirectory(properties.cacheRoot())) {
            return 0;
        }
        try (Stream<Path> entries = Files.find(properties.cacheRoot(), 3,
                (path, attributes) -> attributes.isDirectory() && path.getFileName().toString().contains(".git"))) {
            for (final Path cache : entries.toList()) {
                final String name = cache.getFileName().toString();
                final boolean temporary = name.contains(".git.tmp-");
                if (!temporary && (keep.contains(cache) || modified(cache).isAfter(cutoff))
                        || temporary && modified(cache).isAfter(staleTemporary)) {
                    continue;
                }
                final ReentrantLock lock = locks.computeIfAbsent(cache, path -> new ReentrantLock());
                if (!lock.tryLock()) {
                    continue;
                }
                try {
                    delete(cache);
                    removed++;
                } finally {
                    lock.unlock();
                }
            }
        } catch (final IOException failure) {
            log.warn("Git cache cleanup could not list caches: {}", failure.getClass().getSimpleName());
        }
        return removed;
    }

    private <T> T locked(final Scope scope, final Function<Path, T> action) {
        final Path directory = directory(scope);
        final ReentrantLock lock = locks.computeIfAbsent(directory, path -> new ReentrantLock());
        try {
            if (!lock.tryLock(properties.timeout().toMillis(), TimeUnit.MILLISECONDS)) {
                throw new GitHubClientException(504);
            }
        } catch (final InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new GitHubClientException(504);
        }
        try {
            Files.createDirectories(directory.getParent(), PosixFilePermissions.asFileAttribute(
                    PosixFilePermissions.fromString("rwx------")));
            // The file lock also serializes a second process that shares this storage by mistake.
            try (FileChannel channel = FileChannel.open(directory.resolveSibling(directory.getFileName() + ".lock"),
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                    FileLock ignored = channel.lock()) {
                return action.apply(directory);
            }
        } catch (final IOException failure) {
            throw new UncheckedIOException(failure);
        } catch (final GitCommandException failure) {
            // Git's stderr never holds the token (it lives only in the child's environment); strip URL userinfo anyway.
            log.warn("Git command failed for repositoryId={}: {} exit={} {}", scope.repositoryId(), failure.failure(),
                    failure.exitCode(), failure.error().lines().findFirst().orElse("")
                            .replaceAll("//[^/@\\s]*@", "//").replaceAll("[\\p{Cntrl}]", "")
                            .substring(0, Math.min(200, failure.error().lines().findFirst().orElse("").length())));
            if (failure.failure() == Failure.FAILED && corrupt(failure.error())) {
                log.warn("Git cache for repositoryId={} is corrupt; removing it for rebuild", scope.repositoryId());
                delete(directory);
            }
            throw translate(failure);
        } finally {
            lock.unlock();
        }
    }

    private GitCommand.Result git(final Path directory, final Map<String, String> extra, final List<String> arguments,
            final byte[] input, final BooleanSupplier overLimit) {
        return git(directory, extra, arguments, input, MAX_READ_BYTES, overLimit);
    }

    private GitCommand.Result git(final Path directory, final Map<String, String> extra, final List<String> arguments,
            final byte[] input, final long maxOutput, final BooleanSupplier overLimit) {
        final String scheme = properties.baseUrl().getScheme();
        final List<String> command = new ArrayList<>(List.of(properties.executable(),
                "-c", "core.hooksPath=/dev/null",
                "-c", "credential.helper=",
                "-c", "core.askPass=",
                "-c", "core.fsmonitor=false",
                "-c", "protocol.allow=never",
                "-c", "protocol." + scheme + ".allow=always",
                "-c", "http.followRedirects=false",
                "-c", "submodule.recurse=false",
                "-c", "gc.autoDetach=false",
                "-c", "maintenance.auto=false"));
        command.addAll(arguments);
        final Map<String, String> environment = new HashMap<>();
        environment.put("PATH", System.getenv().getOrDefault("PATH", "/usr/bin:/bin"));
        environment.put("HOME", properties.cacheRoot().toString());
        environment.put("LC_ALL", "C");
        environment.put("GIT_CONFIG_NOSYSTEM", "1");
        environment.put("GIT_CONFIG_GLOBAL", "/dev/null");
        environment.put("GIT_TERMINAL_PROMPT", "0");
        environment.put("GIT_LFS_SKIP_SMUDGE", "1");
        environment.putAll(extra);
        return GitCommand.run(directory, environment, command, input, maxOutput, properties.timeout(), overLimit)
                .requireSuccess();
    }

    /** The token travels only in the child's environment as an HTTP header, never in a URL or argument. */
    private static Map<String, String> credential(final String token) {
        final String basic = Base64.getEncoder().encodeToString(("x-access-token:" + token).getBytes(StandardCharsets.UTF_8));
        return Map.of("GIT_CONFIG_COUNT", "1",
                "GIT_CONFIG_KEY_0", "http.extraHeader",
                "GIT_CONFIG_VALUE_0", "Authorization: Basic " + basic);
    }

    private String remote(final Scope scope) {
        final String base = properties.baseUrl().toString().replaceFirst("/++$", "");
        return base + "/" + scope.owner() + "/" + scope.repository() + ".git";
    }

    private Path directory(final Scope scope) {
        return properties.cacheRoot().resolve(scope.appId()).resolve(Long.toString(scope.installationId()))
                .resolve(scope.repositoryId() + ".git");
    }

    private void acquireFetchSlot() {
        try {
            if (!fetchSlots.tryAcquire(properties.timeout().toMillis(), TimeUnit.MILLISECONDS)) {
                throw new GitHubClientException(503);
            }
        } catch (final InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new GitHubClientException(504);
        }
    }

    private static RuntimeException translate(final GitCommandException failure) {
        return switch (failure.failure()) {
            case TIMEOUT, CANCELLED -> new GitHubClientException(504);
            case STORAGE_LIMIT -> new GitSourceLimitException("Repository exceeds the Git source cache storage limit");
            case OUTPUT_LIMIT -> new GitSourceLimitException("Repository listing exceeds the Git source read limit");
            case UNAVAILABLE -> new GitHubClientException(503);
            case FAILED -> {
                final String error = failure.error().toLowerCase(java.util.Locale.ROOT);
                if (error.contains("authentication failed") || error.contains("403") || error.contains("401")) {
                    yield new GitHubClientException(403);
                }
                if (error.contains("not found") || error.contains("does not appear to be a git repository")
                        || error.contains("couldn't find remote ref")) {
                    yield new GitHubClientException(404);
                }
                yield new GitHubClientException(502);
            }
        };
    }

    private static boolean corrupt(final String error) {
        final String text = error.toLowerCase(java.util.Locale.ROOT);
        return text.contains("corrupt") || text.contains("bad object") || text.contains("not a git repository")
                || text.contains("loose object") || text.contains("packfile");
    }

    private long totalSize() {
        return Files.isDirectory(properties.cacheRoot()) ? size(properties.cacheRoot()) : 0;
    }

    static long size(final Path root) {
        final AtomicLong total = new AtomicLong();
        try {
            Files.walkFileTree(root, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(final Path file, final BasicFileAttributes attributes) {
                    total.addAndGet(attributes.size());
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(final Path file, final IOException failure) {
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (final IOException ignored) {
            // A directory vanishing mid-walk only makes the estimate smaller; the next poll measures again.
        }
        return total.get();
    }

    private static void touch(final Path directory) {
        try {
            Files.setLastModifiedTime(directory, FileTime.from(Instant.now()));
        } catch (final IOException ignored) {
            // A missed touch can only make cleanup evict earlier; the next sync rebuilds.
        }
    }

    private static Instant modified(final Path path) {
        try {
            return Files.getLastModifiedTime(path).toInstant();
        } catch (final IOException missing) {
            return Instant.EPOCH;
        }
    }

    private static void delete(final Path root) {
        if (!Files.exists(root)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(root)) {
            for (final Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        } catch (final NoSuchFileException gone) {
            // Already removed.
        } catch (final IOException failure) {
            log.warn("Could not remove Git cache directory: {}", failure.getClass().getSimpleName());
        }
    }

    /** Cache scope; identifiers are validated so they can never escape the cache root. */
    public record Scope(String appId, long installationId, long repositoryId, String owner, String repository) {
        public Scope {
            if (appId == null || !APP_ID.matcher(appId).matches() || installationId < 0 || repositoryId <= 0
                    || owner == null || !NAME.matcher(owner).matches() || repository == null
                    || !NAME.matcher(repository).matches() || owner.startsWith(".") || repository.startsWith(".")) {
                throw new GitHubClientException(502);
            }
        }
    }

    /** Read-only access to one locked cache. Object names are validated before they reach Git. */
    public final class Reader {
        private final Path directory;

        private Reader(final Path directory) {
            this.directory = directory;
        }

        /** True when {@code sha} is a commit present in the cache. */
        public boolean hasCommit(final String sha) {
            requireSha(sha);
            final Optional<GitObject> object = objects(List.of(sha), false, MAX_READ_BYTES).getFirst();
            return object.isPresent() && object.get().type().equals("commit");
        }

        public boolean containsCommit(final String tip, final String commit) {
            requireSha(tip);
            requireSha(commit);
            return hasCommit(tip) && hasCommit(commit) && git(directory, Map.of(),
                    List.of("rev-list", "-1", commit, "--not", tip), null, () -> false).output().length == 0;
        }

        /** Every entry of the commit's tree, recursively, with Git's mode, type, object ID and blob size. */
        public List<TreeEntry> tree(final String commitSha) {
            requireSha(commitSha);
            final byte[] output = git(directory, Map.of(),
                    List.of("ls-tree", "-r", "-l", "-z", "--full-tree", commitSha), null, () -> false).output();
            final List<TreeEntry> entries = new ArrayList<>();
            int start = 0;
            for (int index = 0; index < output.length; index++) {
                if (output[index] != 0) {
                    continue;
                }
                final int tab = indexOf(output, (byte) '\t', start, index);
                final String[] header = new String(output, start, tab - start, StandardCharsets.US_ASCII).trim()
                        .split(" +");
                final byte[] path = java.util.Arrays.copyOfRange(output, tab + 1, index);
                entries.add(new TreeEntry(header[0], header[1], header[2],
                        header[3].equals("-") ? -1 : Long.parseLong(header[3]), path));
                start = index + 1;
            }
            return entries;
        }

        /**
         * Looks up each object name ({@code <sha>} or {@code <commit>:<path>}); empty when it does not exist. With
         * {@code content}, blob bytes are included up to {@code maxBytes} in total.
         */
        public List<Optional<GitObject>> objects(final List<String> names, final boolean content, final long maxBytes) {
            final StringBuilder input = new StringBuilder();
            for (final String name : names) {
                if (name.indexOf('\n') >= 0 || name.isBlank() || !SHA.matcher(name.split(":", 2)[0]).matches()) {
                    throw new GitHubClientException(502);
                }
                input.append(name).append('\n');
            }
            final byte[] output = git(directory, Map.of(),
                    List.of("cat-file", content ? "--batch" : "--batch-check"),
                    input.toString().getBytes(StandardCharsets.UTF_8),
                    maxBytes + 128L * names.size(), () -> false).output();
            final List<Optional<GitObject>> result = new ArrayList<>();
            int position = 0;
            for (int index = 0; index < names.size(); index++) {
                final int end = indexOf(output, (byte) '\n', position, output.length);
                final String header = new String(output, position, end - position, StandardCharsets.UTF_8);
                position = end + 1;
                final String[] parts = header.split(" ");
                if (parts.length != 3 || !SHA.matcher(parts[0]).matches()) {
                    result.add(Optional.empty());
                    continue;
                }
                final long size = Long.parseLong(parts[2]);
                byte[] bytes = null;
                if (content) {
                    bytes = java.util.Arrays.copyOfRange(output, position, Math.toIntExact(position + size));
                    position += Math.toIntExact(size) + 1;
                }
                result.add(Optional.of(new GitObject(parts[0], parts[1], size, bytes)));
            }
            return result;
        }

        /** Commits reachable from {@code commitSha} that touched {@code path}, newest first, with their parents. */
        public List<List<String>> log(final String commitSha, final String path) {
            requireSha(commitSha);
            final String text = new String(git(directory, Map.of(),
                    List.of("log", "--format=%H %P", commitSha, "--", path), null, () -> false).output(),
                    StandardCharsets.US_ASCII);
            return text.lines().filter(line -> !line.isBlank()).map(line -> List.of(line.trim().split(" "))).toList();
        }

        /**
         * Commits reachable from {@code commitSha} that touched {@code path}, newest first, following renames: each with
         * its committer time and the file's path at that commit.
         */
        public List<PathCommit> history(final String commitSha, final String path) {
            requireSha(commitSha);
            final String text = new String(git(directory, Map.of(), List.of("-c", "core.quotePath=false", "log", "--follow",
                    "--format=commit %H %ct", "--name-only", commitSha, "--", path), null, () -> false).output(), StandardCharsets.UTF_8);
            final List<PathCommit> commits = new ArrayList<>();
            String sha = null;
            Instant at = null;
            for (final String line : text.lines().toList()) {
                if (line.startsWith("commit ")) {
                    final String[] parts = line.split(" ");
                    sha = parts[1];
                    at = Instant.ofEpochSecond(Long.parseLong(parts[2]));
                } else if (!line.isBlank() && sha != null) {
                    commits.add(new PathCommit(sha, at, line));
                    sha = null;
                }
            }
            return commits;
        }

        /**
         * First-parent history of {@code path} from {@code commitSha}, following renames, newest first: one entry per merge
         * or direct commit, with its committer time, subject and the file's path at that commit.
         */
        public List<MainlineCommit> mainline(final String commitSha, final String path) {
            requireSha(commitSha);
            final String text = new String(git(directory, Map.of(), List.of("-c", "core.quotePath=false", "log", "--follow", "--first-parent",
                    "--format=commit %H %ct %s", "--name-only", commitSha, "--", path), null, () -> false).output(), StandardCharsets.UTF_8);
            final List<MainlineCommit> commits = new ArrayList<>();
            String[] header = null;
            for (final String line : text.lines().toList()) {
                if (line.startsWith("commit ")) {
                    header = line.split(" ", 4);
                } else if (!line.isBlank() && header != null) {
                    commits.add(new MainlineCommit(header[1], Instant.ofEpochSecond(Long.parseLong(header[2])), header.length > 3 ? header[3] : "", line));
                    header = null;
                }
            }
            return commits;
        }

        /** Paths each commit changed against its first parent. */
        public Map<String, List<String>> changedPaths(final List<String> shas) {
            final StringBuilder input = new StringBuilder();
            shas.forEach(sha -> {
                requireSha(sha);
                input.append(sha).append('\n');
            });
            final String text = new String(git(directory, Map.of(), List.of("-c", "core.quotePath=false", "diff-tree", "--stdin", "--root", "-r",
                    "--name-only", "-m", "--first-parent"), input.toString().getBytes(StandardCharsets.UTF_8), () -> false).output(), StandardCharsets.UTF_8);
            final Map<String, List<String>> result = new LinkedHashMap<>();
            List<String> current = null;
            for (final String line : text.lines().toList()) {
                if (SHA.matcher(line).matches() && shas.contains(line)) {
                    current = result.computeIfAbsent(line, ignored -> new ArrayList<>());
                } else if (!line.isBlank() && current != null) {
                    current.add(line);
                }
            }
            return result;
        }

        /** The commit a ref fetched by {@link GitSourceCache#fetch} points to, if it was fetched. */
        public Optional<String> fetched(final String ref) {
            if (!REF.matcher(ref).matches()) {
                throw new GitHubClientException(502);
            }
            final List<String> arguments = List.of("for-each-ref", "--format=%(objectname)",
                    LOCAL_PREFIX + ref.substring("refs/".length()));
            final String sha = new String(git(directory, Map.of(), arguments, null, () -> false).output(),
                    StandardCharsets.US_ASCII).trim();
            return SHA.matcher(sha).matches() ? Optional.of(sha) : Optional.empty();
        }

        private static void requireSha(final String sha) {
            if (sha == null || !SHA.matcher(sha).matches()) {
                throw new GitHubClientException(502);
            }
        }

        private static int indexOf(final byte[] data, final byte value, final int from, final int to) {
            for (int index = from; index < to; index++) {
                if (data[index] == value) {
                    return index;
                }
            }
            throw new GitHubClientException(502);
        }
    }

    public record TreeEntry(String mode, String type, String objectSha, long size, byte[] rawPath) {
        public boolean regularFile() {
            return type.equals("blob") && (mode.equals("100644") || mode.equals("100755"));
        }

        @Override
        public boolean equals(final Object other) {
            return other instanceof TreeEntry entry && size == entry.size && Objects.equals(mode, entry.mode)
                    && Objects.equals(type, entry.type) && Objects.equals(objectSha, entry.objectSha)
                    && Arrays.equals(rawPath, entry.rawPath);
        }

        @Override
        public int hashCode() {
            return Objects.hash(mode, type, objectSha, size, Arrays.hashCode(rawPath));
        }

        @Override
        public String toString() {
            return "TreeEntry[mode=" + mode + ", type=" + type + ", objectSha=" + objectSha + ", size=" + size + "]";
        }
    }

    public record GitObject(String sha, String type, long size, byte[] content) {
        @Override
        public boolean equals(final Object other) {
            return other instanceof GitObject object && size == object.size && Objects.equals(sha, object.sha)
                    && Objects.equals(type, object.type) && Arrays.equals(content, object.content);
        }

        @Override
        public int hashCode() {
            return Objects.hash(sha, type, size, Arrays.hashCode(content));
        }

        // Content is never printed.
        @Override
        public String toString() {
            return "GitObject[sha=" + sha + ", type=" + type + ", size=" + size + "]";
        }
    }

    /** A commit that touched a file, when it was committed, and the file's path in it. */
    public record PathCommit(String sha, Instant committedAt, String path) { }

    public record MainlineCommit(String sha, Instant committedAt, String subject, String path) { }
}
