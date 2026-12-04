package com.specmorrow.infra.configuration.github;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * A local bare repository standing in for a GitHub remote, served to {@link GitSourceCache} over {@code file://}.
 * Commits are built with plumbing commands and fixed dates (2026-01-01 unless given), so equal content always yields the same SHA.
 */
public final class GitTestRemote {
    private static final String DATE = "2026-01-01T00:00:00Z";
    private final Path directory;
    private int sequence;
    private String date = DATE;

    private GitTestRemote(final Path directory) {
        this.directory = directory;
    }

    /** Recreates {@code <remotes>/<owner>/<repository>.git} empty. */
    public static GitTestRemote create(final Path remotes, final String owner, final String repository) {
        final Path directory = remotes.resolve(owner).resolve(repository + ".git");
        delete(directory);
        try {
            Files.createDirectories(directory);
        } catch (final IOException failure) {
            throw new UncheckedIOException(failure);
        }
        final GitTestRemote remote = new GitTestRemote(directory);
        remote.git(null, "init", "--bare", "--quiet");
        return remote;
    }

    /** A cache over {@code file://<remotes>} with the given limits; the token service always answers "token". */
    public static GitSourceCache cache(final Path root, final Path remotes, final GitHubInstallationTokenService tokens,
            final long maxCacheBytes, final java.time.Duration timeout) {
        return new GitSourceCache(new GitSourceProperties(root, remotes.toUri(), null, timeout,
                org.springframework.util.unit.DataSize.ofBytes(maxCacheBytes),
                org.springframework.util.unit.DataSize.ofGigabytes(1), 2, null), tokens);
    }

    /** Commits {@code files} as the complete tree on top of {@code ref}'s tip, moves {@code ref}, returns the SHA. */
    public String commit(final String ref, final Map<?, ?> files) {
        final String parent = tip(ref);
        final String sha = commit(parent == null ? List.of() : List.of(parent), files);
        ref(ref, sha);
        return sha;
    }

    /** {@link #commit(String, Map)} with {@code at} as its author and committer date. */
    public String commit(final String ref, final Map<?, ?> files, final String at) {
        final String previous = date;
        date = at;
        try {
            return commit(ref, files);
        } finally {
            date = previous;
        }
    }

    /**
     * A commit with exactly {@code parents} and {@code files} as its tree. Values are text, raw {@code byte[]},
     * {@link Symlink} or {@link Submodule}; keys are paths, or {@link RawPath} for non-UTF-8 names.
     */
    public String commit(final List<String> parents, final Map<?, ?> files) {
        return commit(parents, files, (String) null);
    }

    /** {@link #commit(List, Map)} with {@code message}, or a numbered message when null. */
    public String commit(final List<String> parents, final Map<?, ?> files, final String message) {
        final Path index = directory.resolve("test-index-" + sequence);
        final ByteArrayOutputStream entries = new ByteArrayOutputStream();
        try {
            for (final Map.Entry<?, ?> file : files.entrySet()) {
                final byte[] path = file.getKey() instanceof RawPath raw
                        ? raw.bytes() : file.getKey().toString().getBytes(StandardCharsets.UTF_8);
                final String entry;
                if (file.getValue() instanceof Submodule submodule) {
                    entry = "160000 " + submodule.commitSha();
                } else {
                    final byte[] content = file.getValue() instanceof Symlink link
                            ? link.target().getBytes(StandardCharsets.UTF_8)
                            : file.getValue() instanceof byte[] bytes ? bytes
                            : file.getValue().toString().getBytes(StandardCharsets.UTF_8);
                    final String blob = text(null, content, "hash-object", "-w", "--stdin");
                    entry = (file.getValue() instanceof Symlink ? "120000 " : "100644 ") + blob;
                }
                entries.write((entry + "\t").getBytes(StandardCharsets.US_ASCII));
                entries.write(path);
                entries.write(0);
            }
            text(index, entries.toByteArray(), "update-index", "-z", "--index-info");
            final String tree = text(index, null, "write-tree");
            final List<String> arguments = new ArrayList<>(List.of("commit-tree", tree, "-m", message == null ? "commit " + sequence : message));
            sequence++;
            parents.forEach(parent -> {
                arguments.add("-p");
                arguments.add(parent);
            });
            return text(null, null, arguments.toArray(String[]::new));
        } catch (final IOException failure) {
            throw new UncheckedIOException(failure);
        } finally {
            delete(index);
        }
    }

    public void ref(final String ref, final String sha) {
        git(null, "update-ref", ref, sha);
    }

    public void deleteRef(final String ref) {
        git(null, "update-ref", "-d", ref);
    }

    public Path path() {
        return directory;
    }

    /** The commit {@code ref} points to, or null. */
    public String tip(final String ref) {
        final String sha = text(null, null, "for-each-ref", "--format=%(objectname)", ref);
        return sha.isBlank() ? null : sha;
    }

    private String text(final Path index, final byte[] input, final String... arguments) {
        return new String(git(index, input, arguments), StandardCharsets.UTF_8).trim();
    }

    private byte[] git(final Path index, final String... arguments) {
        return git(index, null, arguments);
    }

    private byte[] git(final Path index, final byte[] input, final String... arguments) {
        final List<String> command = new ArrayList<>(List.of("git", "--git-dir=" + directory));
        command.addAll(List.of(arguments));
        final ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true);
        builder.environment().put("GIT_CONFIG_NOSYSTEM", "1");
        builder.environment().put("GIT_CONFIG_GLOBAL", "/dev/null");
        for (final String role : List.of("AUTHOR", "COMMITTER")) {
            builder.environment().put("GIT_" + role + "_NAME", "Test");
            builder.environment().put("GIT_" + role + "_EMAIL", "test@example.invalid");
            builder.environment().put("GIT_" + role + "_DATE", date);
        }
        if (index != null) {
            builder.environment().put("GIT_INDEX_FILE", index.toString());
        }
        try {
            final Process process = builder.start();
            try (java.io.OutputStream stdin = process.getOutputStream()) {
                if (input != null) {
                    stdin.write(input);
                }
            }
            final byte[] output = process.getInputStream().readAllBytes();
            if (process.waitFor() != 0) {
                throw new IllegalStateException("git " + String.join(" ", arguments) + ": "
                        + new String(output, StandardCharsets.UTF_8));
            }
            return output;
        } catch (final IOException failure) {
            throw new UncheckedIOException(failure);
        } catch (final InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        }
    }

    public static void delete(final Path root) {
        if (!Files.exists(root)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(root)) {
            for (final Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        } catch (final IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    public record Symlink(String target) { }

    public record Submodule(String commitSha) { }

    public record RawPath(byte[] bytes) { }
}
