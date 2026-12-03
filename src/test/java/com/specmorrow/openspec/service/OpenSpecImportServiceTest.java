package com.specmorrow.openspec.service;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import com.specmorrow.infra.configuration.github.GitHubClientException;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.infra.configuration.github.GitHubRepositoryReadService.RepositoryHead;
import com.specmorrow.infra.configuration.github.GitTestRemote;
import com.specmorrow.openspec.exception.InvalidOpenSpecImportException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("OpenSpecImportService")
class OpenSpecImportServiceTest {
    @TempDir
    Path temp;

    private GitTestRemote remote;
    private OpenSpecImportService service;

    @BeforeEach
    void setUp() {
        final Path remotes = temp.resolve("remotes");
        remote = GitTestRemote.create(remotes, "owner", "repo");
        final GitHubInstallationTokenService tokens = mock(GitHubInstallationTokenService.class);
        when(tokens.token(org.mockito.ArgumentMatchers.eq("app"), org.mockito.ArgumentMatchers.eq(42L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("token");
        service = new OpenSpecImportService(
                GitTestRemote.cache(temp.resolve("cache"), remotes, tokens, 256L * 1024 * 1024, Duration.ofSeconds(30)));
    }

    private List<OpenSpecImportService.ImportedFile> fetch(final String sha) {
        return service.fetch("app", 42, new RepositoryHead(1234, "owner", "repo", "main", sha));
    }

    @Nested
    @DisplayName("fetch")
    class Fetch {
        @Test
        @DisplayName("Should import more than 200 files when they are within the import limit")
        void importsMoreThanTwoHundredFiles() {
            // Arrange
            final Map<String, String> files = new HashMap<>();
            for (int index = 0; index < 201; index++) {
                files.put("openspec/changes/change-" + index + "/proposal.md", "x");
            }
            final String sha = remote.commit("refs/heads/main", files);

            // Act
            final List<OpenSpecImportService.ImportedFile> imported = fetch(sha);

            // Assert
            assertThat(imported).hasSize(201);
        }

        @Test
        @DisplayName("Should normalize supported roots and preserve archive state when importing one commit")
        void normalizesSupportedRoots() {
            // Arrange
            final String sha = remote.commit("refs/heads/main", Map.of(
                    "openspec/specs/project/spec.md", "content-1",
                    "specs/account/spec.md", "content-2",
                    "openspec/changes/proposal-one/proposal.md", "content-3",
                    "openspec/changes/archive/old-one/proposal.md", "content-4",
                    "openspec/archive/old-two/proposal.md", "content-5",
                    "changes/archive/old-three/proposal.md", "content-6",
                    "archive/old-four/proposal.md", "content-7",
                    "README.md", "content-8"));

            // Act
            final List<OpenSpecImportService.ImportedFile> files = fetch(sha);

            // Assert
            assertThat(files)
                    .extracting(OpenSpecImportService.ImportedFile::path)
                    .containsExactly(
                            "archive/old-four/proposal.md",
                            "archive/old-two/proposal.md",
                            "changes/archive/old-one/proposal.md",
                            "changes/archive/old-three/proposal.md",
                            "changes/proposal-one/proposal.md",
                            "specs/account/spec.md",
                            "specs/project/spec.md");
            assertThat(files).filteredOn(OpenSpecImportService.ImportedFile::archived).hasSize(4);
        }

        @Test
        @DisplayName("Should store exact content with its SHA-256 hash")
        void keepsExactContentAndHash() throws Exception {
            // Arrange
            final String content = "### Requirement: Ünicode\r\n\nThe system SHALL keep bytes.\n";
            final String sha = remote.commit("refs/heads/main", Map.of("openspec/specs/a/spec.md", content));

            // Act
            final OpenSpecImportService.ImportedFile file = fetch(sha).getFirst();

            // Assert
            assertThat(file.content()).isEqualTo(content);
            assertThat(file.contentHash()).isEqualTo(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(content.getBytes(StandardCharsets.UTF_8))));
        }

        @Test
        @DisplayName("Should import the selected commit even when the branch moved before the fetch")
        void importsSelectedShaAfterBranchMoves() {
            // Arrange
            final String selected = remote.commit("refs/heads/main", Map.of("openspec/specs/a/spec.md", "old"));
            remote.commit("refs/heads/main", Map.of("openspec/specs/a/spec.md", "new"));

            // Act
            final List<OpenSpecImportService.ImportedFile> files = fetch(selected);

            // Assert
            assertThat(files).extracting(OpenSpecImportService.ImportedFile::content).containsExactly("old");
        }

        @Test
        @DisplayName("Should fail when the selected commit is not reachable from the fetched branch")
        void failsWhenCommitUnavailable() {
            // Arrange
            final String rewritten = remote.commit("refs/heads/main", Map.of("openspec/specs/a/spec.md", "old"));
            remote.ref("refs/heads/main", remote.commit(List.of(), Map.of("openspec/specs/a/spec.md", "new")));

            // Act / Assert
            assertThatThrownBy(() -> fetch(rewritten))
                    .isInstanceOfSatisfying(GitHubClientException.class, failure ->
                            assertThat(failure.statusCode()).isEqualTo(404));
        }

        @Test
        @DisplayName("Should reject a recognized symlink instead of resolving it")
        void rejectsSymlink() {
            // Arrange
            final String sha = remote.commit("refs/heads/main", Map.of(
                    "openspec/specs/a/spec.md", "text",
                    "openspec/specs/b/spec.md", new GitTestRemote.Symlink("../a/spec.md")));

            // Act / Assert
            assertThatThrownBy(() -> fetch(sha)).isInstanceOf(InvalidOpenSpecImportException.class)
                    .hasMessageContaining("symlink or submodule");
        }

        @Test
        @DisplayName("Should reject a recognized submodule entry")
        void rejectsSubmodule() {
            // Arrange
            final String other = remote.commit(List.of(), Map.of("x", "y"));
            final String sha = remote.commit("refs/heads/main", Map.of(
                    "openspec/specs/a/spec.md", "text",
                    "openspec/changes/linked.md", new GitTestRemote.Submodule(other)));

            // Act / Assert
            assertThatThrownBy(() -> fetch(sha)).isInstanceOf(InvalidOpenSpecImportException.class)
                    .hasMessageContaining("symlink or submodule");
        }

        @Test
        @DisplayName("Should reject invalid UTF-8 content")
        void rejectsInvalidContent() {
            // Arrange
            final String sha = remote.commit("refs/heads/main",
                    Map.of("openspec/specs/a/spec.md", new byte[] {'a', (byte) 0xC3}));

            // Act / Assert
            assertThatThrownBy(() -> fetch(sha)).isInstanceOf(InvalidOpenSpecImportException.class)
                    .hasMessageContaining("not valid UTF-8");
        }

        @Test
        @DisplayName("Should reject a recognized path that is not valid UTF-8")
        void rejectsInvalidPath() {
            // Arrange
            final byte[] path = "openspec/changes/x?.md".getBytes(StandardCharsets.US_ASCII);
            path[18] = (byte) 0xFF;
            final String sha = remote.commit("refs/heads/main", Map.of(
                    "openspec/specs/a/spec.md", "text", new GitTestRemote.RawPath(path), "text"));

            // Act / Assert
            assertThatThrownBy(() -> fetch(sha)).isInstanceOf(InvalidOpenSpecImportException.class)
                    .hasMessageContaining("invalid OpenSpec path");
        }

        @Test
        @DisplayName("Should reject two repository paths that normalize to the same OpenSpec path")
        void rejectsCollisions() {
            // Arrange
            final String sha = remote.commit("refs/heads/main", Map.of(
                    "openspec/specs/a/spec.md", "one", "specs/a/spec.md", "two"));

            // Act / Assert
            assertThatThrownBy(() -> fetch(sha)).isInstanceOf(InvalidOpenSpecImportException.class)
                    .hasMessageContaining("conflicting");
        }

        @Test
        @DisplayName("Should reject a file larger than 1 MiB before reading it")
        void rejectsLargeFile() {
            // Arrange
            final String sha = remote.commit("refs/heads/main",
                    Map.of("openspec/specs/a/spec.md", "x".repeat(1_048_577)));

            // Act / Assert
            assertThatThrownBy(() -> fetch(sha)).isInstanceOf(InvalidOpenSpecImportException.class)
                    .hasMessageContaining("exceeds 1 MiB");
        }

        @Test
        @DisplayName("Should reject a commit without recognized OpenSpec files")
        void rejectsEmptyImport() {
            // Arrange
            final String sha = remote.commit("refs/heads/main", Map.of("README.md", "text"));

            // Act / Assert
            assertThatThrownBy(() -> fetch(sha)).isInstanceOf(InvalidOpenSpecImportException.class)
                    .hasMessageContaining("No usable OpenSpec content");
        }
    }
}
