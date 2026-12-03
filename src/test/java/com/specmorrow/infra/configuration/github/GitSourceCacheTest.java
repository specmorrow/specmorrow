package com.specmorrow.infra.configuration.github;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("GitSourceCache")
class GitSourceCacheTest {
    private static final String TOKEN = "ghs_secret-installation-token";
    private static final GitSourceCache.Scope SCOPE = new GitSourceCache.Scope("app", 42, 1234, "acme", "specs");

    @TempDir
    Path temp;

    private Path root;
    private Path remotes;
    private GitTestRemote remote;
    private GitHubInstallationTokenService tokens;

    @BeforeEach
    void setUp() {
        root = temp.resolve("cache");
        remotes = temp.resolve("remotes");
        remote = GitTestRemote.create(remotes, "acme", "specs");
        tokens = mock(GitHubInstallationTokenService.class);
        when(tokens.token(org.mockito.ArgumentMatchers.eq("app"), org.mockito.ArgumentMatchers.eq(42L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(TOKEN);
        when(tokens.token(org.mockito.ArgumentMatchers.eq("app"), org.mockito.ArgumentMatchers.eq(43L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(TOKEN);
    }

    private GitSourceCache cache() {
        return GitTestRemote.cache(root, remotes, tokens, 256L * 1024 * 1024, Duration.ofSeconds(30));
    }

    private Path directory(final GitSourceCache.Scope scope) {
        return root.resolve(scope.appId()).resolve(Long.toString(scope.installationId()))
                .resolve(scope.repositoryId() + ".git");
    }

    @Nested
    @DisplayName("fetch")
    class Fetch {
        @Test
        @DisplayName("Should create one bare cache and fetch later revisions into it incrementally")
        void createsThenFetchesIncrementally() throws Exception {
            // Arrange
            final GitSourceCache cache = cache();
            final String first = remote.commit("refs/heads/main", Map.of("openspec/specs/a/spec.md", "one\n"));

            // Act
            cache.fetch(SCOPE, List.of("refs/heads/main"));
            final Object inode = Files.getAttribute(directory(SCOPE), "unix:ino");
            final String second = remote.commit("refs/heads/main", Map.of("openspec/specs/a/spec.md", "two\n"));
            cache.fetch(SCOPE, List.of("refs/heads/main"));

            // Assert
            assertThat(Files.getAttribute(directory(SCOPE), "unix:ino")).isEqualTo(inode);
            assertThat(Files.exists(directory(SCOPE).resolve("HEAD"))).isTrue();
            assertThat(Files.exists(directory(SCOPE).resolve("index"))).isFalse();
            final boolean both = cache.read(SCOPE, git -> git.hasCommit(first) && git.hasCommit(second));
            final java.util.Optional<String> tip = cache.read(SCOPE, git -> git.fetched("refs/heads/main"));
            assertThat(both).isTrue();
            assertThat(tip).contains(second);
        }

        @Test
        @DisplayName("Should keep caches of different installations for the same repository separate")
        void separatesInstallations() {
            // Arrange
            final GitSourceCache cache = cache();
            final String sha = remote.commit("refs/heads/main", Map.of("specs/a/spec.md", "one\n"));
            final GitSourceCache.Scope other = new GitSourceCache.Scope("app", 43, 1234, "acme", "specs");

            // Act
            cache.fetch(SCOPE, List.of("refs/heads/main"));

            // Assert
            assertThat(Files.isDirectory(directory(SCOPE))).isTrue();
            assertThat(Files.exists(directory(other))).isFalse();
            assertThatThrownBy(() -> cache.read(other, git -> git.hasCommit(sha)))
                    .isInstanceOfSatisfying(GitHubClientException.class, failure ->
                            assertThat(failure.statusCode()).isEqualTo(404));
        }

        @Test
        @DisplayName("Should keep the installation token out of persisted Git configuration and cache files")
        void persistsNoCredential() throws Exception {
            // Arrange
            final GitSourceCache cache = cache();
            remote.commit("refs/heads/main", Map.of("specs/a/spec.md", "one\n"));

            // Act
            cache.fetch(SCOPE, List.of("refs/heads/main"));

            // Assert
            final String encoded = java.util.Base64.getEncoder()
                    .encodeToString(("x-access-token:" + TOKEN).getBytes(StandardCharsets.UTF_8));
            try (Stream<Path> files = Files.walk(root)) {
                for (final Path file : files.filter(Files::isRegularFile).toList()) {
                    final String content = new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1);
                    assertThat(content).doesNotContain(TOKEN).doesNotContain(encoded);
                }
            }
            assertThat(Files.readString(directory(SCOPE).resolve("config"))).doesNotContain("extraHeader");
        }

        @Test
        @DisplayName("Should fail without publishing a cache when the remote is inaccessible")
        void failsOnInaccessibleRemote() {
            // Arrange
            final GitSourceCache cache = cache();
            final GitSourceCache.Scope missing = new GitSourceCache.Scope("app", 42, 99, "acme", "missing");

            // Act / Assert
            assertThatThrownBy(() -> cache.fetch(missing, List.of("refs/heads/main")))
                    .isInstanceOf(GitHubClientException.class);
            assertThat(Files.exists(directory(missing))).isFalse();
            assertThat(leftovers()).isEmpty();
        }

        @Test
        @DisplayName("Should terminate a fetch that exceeds the storage limit and clean up the partial clone")
        void enforcesStorageLimit() {
            // Arrange
            final byte[] noise = new byte[2 * 1024 * 1024];
            new Random(1).nextBytes(noise);
            remote.commit("refs/heads/main", Map.of("big.bin", noise));
            final GitSourceCache cache = GitTestRemote.cache(root, remotes, tokens, 64 * 1024, Duration.ofSeconds(30));

            // Act / Assert
            assertThatThrownBy(() -> cache.fetch(SCOPE, List.of("refs/heads/main")))
                    .isInstanceOf(GitSourceLimitException.class);
            assertThat(Files.exists(directory(SCOPE))).isFalse();
            assertThat(leftovers()).isEmpty();
        }

        @Test
        @DisplayName("Should kill a Git process that exceeds its deadline and clean up the partial clone")
        void enforcesDeadline() throws Exception {
            // Arrange
            final GitSourceCache cache = slowCache(Duration.ofMillis(500));

            // Act / Assert
            final long started = System.nanoTime();
            assertThatThrownBy(() -> cache.fetch(SCOPE, List.of("refs/heads/main")))
                    .isInstanceOfSatisfying(GitHubClientException.class, failure ->
                            assertThat(failure.statusCode()).isEqualTo(504));
            assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(5));
            assertThat(leftovers()).isEmpty();
        }

        @Test
        @DisplayName("Should kill the Git process and clean up when the calling thread is cancelled")
        void stopsOnCancellation() throws Exception {
            // Arrange
            final GitSourceCache cache = slowCache(Duration.ofSeconds(30));
            final AtomicReference<Throwable> failure = new AtomicReference<>();
            final Thread worker = Thread.ofPlatform().start(() -> {
                try {
                    cache.fetch(SCOPE, List.of("refs/heads/main"));
                } catch (final RuntimeException thrown) {
                    failure.set(thrown);
                }
            });
            Thread.sleep(500);

            // Act
            worker.interrupt();
            worker.join(5_000);

            // Assert
            assertThat(worker.isAlive()).isFalse();
            assertThat(failure.get()).isInstanceOf(GitHubClientException.class);
            assertThat(leftovers()).isEmpty();
        }

        @Test
        @DisplayName("Should reject a ref that is not a branch or PR head")
        void rejectsArbitraryRefs() {
            // Act / Assert
            assertThatThrownBy(() -> cache().fetch(SCOPE, List.of("refs/heads/main:refs/heads/other")))
                    .isInstanceOf(GitHubClientException.class);
            assertThatThrownBy(() -> cache().fetch(SCOPE, List.of("--upload-pack=touch")))
                    .isInstanceOf(GitHubClientException.class);
        }

        private GitSourceCache slowCache(final Duration timeout) throws Exception {
            final Path script = temp.resolve("slow-git");
            Files.writeString(script, "#!/bin/sh\nsleep 30\n");
            Files.setPosixFilePermissions(script, PosixFilePermissions.fromString("rwx------"));
            return new GitSourceCache(new GitSourceProperties(root, remotes.toUri(), script.toString(), timeout,
                    null, org.springframework.util.unit.DataSize.ofGigabytes(1), 1, null), tokens);
        }
    }

    @Nested
    @DisplayName("read")
    class Read {
        @Test
        @DisplayName("Should remove a corrupt cache so the next fetch rebuilds it")
        void rebuildsCorruptCache() throws Exception {
            // Arrange
            final GitSourceCache cache = cache();
            final String sha = remote.commit("refs/heads/main", Map.of("specs/a/spec.md", "one\n"));
            cache.fetch(SCOPE, List.of("refs/heads/main"));
            try (Stream<Path> objects = Files.walk(directory(SCOPE).resolve("objects"))) {
                for (final Path object : objects.filter(Files::isRegularFile).toList()) {
                    Files.delete(object);
                    Files.write(object, new byte[] {1, 2, 3});
                }
            }

            // Act
            assertThatThrownBy(() -> cache.read(SCOPE, git -> git.tree(sha)))
                    .isInstanceOf(GitHubClientException.class);
            final boolean removed = !Files.exists(directory(SCOPE));
            cache.fetch(SCOPE, List.of("refs/heads/main"));

            // Assert
            assertThat(removed).isTrue();
            final List<GitSourceCache.TreeEntry> rebuilt = cache.read(SCOPE, git -> git.tree(sha));
            assertThat(rebuilt).hasSize(1);
        }

        @Test
        @DisplayName("Should report non-regular entries and file sizes from the tree")
        void listsTreeEntries() {
            // Arrange
            final GitSourceCache cache = cache();
            final String sha = remote.commit("refs/heads/main", Map.of(
                    "specs/a/spec.md", "one\n",
                    "specs/b/spec.md", new GitTestRemote.Symlink("../a/spec.md")));
            cache.fetch(SCOPE, List.of("refs/heads/main"));

            // Act
            final List<GitSourceCache.TreeEntry> tree = cache.read(SCOPE, git -> git.tree(sha));

            // Assert
            assertThat(tree).extracting(entry -> new String(entry.rawPath(), StandardCharsets.UTF_8))
                    .containsExactly("specs/a/spec.md", "specs/b/spec.md");
            assertThat(tree.get(0).regularFile()).isTrue();
            assertThat(tree.get(0).size()).isEqualTo(4);
            assertThat(tree.get(1).regularFile()).isFalse();
        }
    }

    @Nested
    @DisplayName("evictIdle")
    class EvictIdle {
        @Test
        @DisplayName("Should evict idle unreferenced caches and keep referenced ones")
        void evictsOnlyIdleUnreferenced() throws Exception {
            // Arrange
            final GitSourceCache cache = cache();
            remote.commit("refs/heads/main", Map.of("specs/a/spec.md", "one\n"));
            final GitSourceCache.Scope other = new GitSourceCache.Scope("app", 43, 1234, "acme", "specs");
            cache.fetch(SCOPE, List.of("refs/heads/main"));
            cache.fetch(other, List.of("refs/heads/main"));
            final FileTime old = FileTime.from(Instant.now().minus(Duration.ofDays(8)));
            Files.setLastModifiedTime(directory(SCOPE), old);
            Files.setLastModifiedTime(directory(other), old);

            // Act
            final int removed = cache.evictIdle(Set.of(other));

            // Assert
            assertThat(removed).isEqualTo(1);
            assertThat(Files.exists(directory(SCOPE))).isFalse();
            assertThat(Files.exists(directory(other))).isTrue();
        }

        @Test
        @DisplayName("Should not evict a cache that is being read")
        void skipsCacheInUse() throws Exception {
            // Arrange
            final GitSourceCache cache = cache();
            remote.commit("refs/heads/main", Map.of("specs/a/spec.md", "one\n"));
            cache.fetch(SCOPE, List.of("refs/heads/main"));
            final CountDownLatch reading = new CountDownLatch(1);
            final CountDownLatch release = new CountDownLatch(1);
            final Thread reader = Thread.ofPlatform().start(() -> cache.read(SCOPE, git -> {
                try {
                    Files.setLastModifiedTime(directory(SCOPE), FileTime.from(Instant.now().minus(Duration.ofDays(8))));
                    reading.countDown();
                    release.await();
                } catch (final Exception interrupted) {
                    throw new IllegalStateException(interrupted);
                }
                return null;
            }));
            reading.await();

            // Act
            final int removed = cache.evictIdle(Set.of());
            release.countDown();
            reader.join();

            // Assert
            assertThat(removed).isZero();
            assertThat(Files.exists(directory(SCOPE))).isTrue();
        }
    }

    private List<Path> leftovers() {
        if (!Files.exists(root)) {
            return List.of();
        }
        try (Stream<Path> paths = Files.walk(root, 3)) {
            return paths.filter(path -> path.getFileName().toString().contains(".tmp-")).toList();
        } catch (final java.io.IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    }
}
