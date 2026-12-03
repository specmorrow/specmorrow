package com.specmorrow.openspec.service;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.infra.configuration.github.GitSourceCache;
import com.specmorrow.infra.configuration.github.GitTestRemote;
import com.specmorrow.openspec.entity.OpenSpecSnapshot;
import com.specmorrow.openspec.entity.OpenSpecSnapshotPriorSpec;
import com.specmorrow.openspec.entity.OpenSpecSnapshotPriorSpec.PriorSpec;
import com.specmorrow.openspec.repository.OpenSpecSnapshotPriorSpecRepository;
import com.specmorrow.openspec.service.OpenSpecImportService.ImportedFile;
import com.specmorrow.project.entity.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("OpenSpecPriorSpecImportService")
class OpenSpecPriorSpecImportServiceTest {
    private static final String ARCHIVE = "openspec/changes/archive/2026-10-02-edit";
    private static final String DELTA = "## MODIFIED Requirements\n### Requirement: One\nText";
    private static final GitSourceCache.Scope SCOPE = new GitSourceCache.Scope("app", 42, 7, "acme", "specs");

    @TempDir
    Path temp;

    private final Project project = mock(Project.class);
    private final OpenSpecSnapshotPriorSpecRepository priorSpecs = mock(OpenSpecSnapshotPriorSpecRepository.class);
    private GitTestRemote remote;
    private GitSourceCache cache;
    private OpenSpecPriorSpecImportService service;

    @BeforeEach
    void setUp() {
        final Path remotes = temp.resolve("remotes");
        remote = GitTestRemote.create(remotes, "acme", "specs");
        final GitHubInstallationTokenService tokens = mock(GitHubInstallationTokenService.class);
        when(tokens.token(org.mockito.ArgumentMatchers.eq("app"), org.mockito.ArgumentMatchers.eq(42L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("token");
        cache = GitTestRemote.cache(temp.resolve("cache"), remotes, tokens, 256L * 1024 * 1024, Duration.ofSeconds(30));
        service = new OpenSpecPriorSpecImportService(cache, priorSpecs);
    }

    private static ImportedFile delta(final String archive, final String capability, final String operation) {
        return new ImportedFile("changes/archive/" + archive + "/specs/" + capability + "/spec.md",
                "## " + operation + " Requirements\n### Requirement: One\nText", "hash", true);
    }

    private List<PriorSpec> fetch(final String head, final List<ImportedFile> imported) {
        cache.fetch(SCOPE, List.of("refs/heads/main"));
        return service.fetch(project, 7L, "app", 42, "acme", "specs", head, imported);
    }

    @Nested
    @DisplayName("needed")
    class Needed {
        @Test
        @DisplayName("Should only need prior baselines for deltas that modify, remove or rename requirements")
        void skipsAddedOnlyDeltas() {
            // Act
            final Map<String, OpenSpecPriorSpecImportService.Archive> needed = OpenSpecPriorSpecImportService.needed(List.of(
                    delta("2026-10-01-add", "account", "ADDED"),
                    delta("2026-10-02-edit", "clm/claim", "MODIFIED"),
                    new ImportedFile("changes/archive/2026-10-02-edit/proposal.md", "## MODIFIED", "h", true),
                    new ImportedFile("specs/account/spec.md", "## MODIFIED Requirements", "h", false)));

            // Assert
            assertThat(needed).containsOnlyKeys("2026-10-02-edit");
            assertThat(needed.get("2026-10-02-edit").folder()).isEqualTo("changes/archive/2026-10-02-edit");
            assertThat(needed.get("2026-10-02-edit").paths()).containsExactly("specs/clm/claim/spec.md");
        }
    }

    @Nested
    @DisplayName("fetch")
    class Fetch {
        @Test
        @DisplayName("Should read the baseline at the parent of the oldest commit that touched the archive folder")
        void readsBaselineAtParentOfArchiveCommit() {
            // Arrange
            final String parent = remote.commit("refs/heads/main", Map.of("openspec/specs/account/spec.md", "Before"));
            remote.commit("refs/heads/main", Map.of("openspec/specs/account/spec.md", "After",
                    ARCHIVE + "/specs/account/spec.md", DELTA));
            final String head = remote.commit("refs/heads/main", Map.of("openspec/specs/account/spec.md", "After",
                    ARCHIVE + "/specs/account/spec.md", DELTA, ARCHIVE + "/tasks.md", "- [x] done"));

            // Act
            final List<PriorSpec> priors = fetch(head, List.of(delta("2026-10-02-edit", "account", "MODIFIED")));

            // Assert
            assertThat(priors).singleElement().satisfies(prior -> {
                assertThat(prior.archive()).isEqualTo("2026-10-02-edit");
                assertThat(prior.path()).isEqualTo("specs/account/spec.md");
                assertThat(prior.available()).isTrue();
                assertThat(prior.content()).isEqualTo("Before");
                assertThat(prior.contentHash()).hasSize(64);
                assertThat(prior.sourceCommitSha()).isEqualTo(parent);
            });
        }

        @Test
        @DisplayName("Should fall back to the repository root when the folder is not under openspec/")
        void fallsBackToRepositoryRoot() {
            // Arrange
            remote.commit("refs/heads/main", Map.of("specs/account/spec.md", "Before"));
            final String head = remote.commit("refs/heads/main", Map.of("specs/account/spec.md", "After",
                    "changes/archive/2026-10-02-edit/specs/account/spec.md", DELTA));

            // Act
            final List<PriorSpec> priors = fetch(head, List.of(delta("2026-10-02-edit", "account", "MODIFIED")));

            // Assert
            assertThat(priors).extracting(PriorSpec::content).containsExactly("Before");
        }

        @Test
        @DisplayName("Should use the parent of the side-branch commit that added the archive, not the merge")
        void followsMergedHistory() {
            // Arrange
            final String base = remote.commit("refs/heads/main", Map.of("openspec/specs/account/spec.md", "Before"));
            final String side = remote.commit(List.of(base), Map.of("openspec/specs/account/spec.md", "After",
                    ARCHIVE + "/specs/account/spec.md", DELTA));
            final String main = remote.commit("refs/heads/main", Map.of("openspec/specs/account/spec.md", "Before",
                    "README.md", "main"));
            final String merge = remote.commit(List.of(main, side), Map.of("openspec/specs/account/spec.md", "After",
                    ARCHIVE + "/specs/account/spec.md", DELTA, "README.md", "main"));
            remote.ref("refs/heads/main", merge);

            // Act
            final List<PriorSpec> priors = fetch(merge, List.of(delta("2026-10-02-edit", "account", "MODIFIED")));

            // Assert
            assertThat(priors).singleElement().satisfies(prior -> {
                assertThat(prior.content()).isEqualTo("Before");
                assertThat(prior.sourceCommitSha()).isEqualTo(base);
            });
        }

        @Test
        @DisplayName("Should read the baseline before a change folder was moved into the archive")
        void readsBeforeArchiveMove() {
            // Arrange
            remote.commit("refs/heads/main", Map.of("openspec/specs/account/spec.md", "Before",
                    "openspec/changes/2026-10-02-edit/specs/account/spec.md", DELTA));
            final String head = remote.commit("refs/heads/main", Map.of("openspec/specs/account/spec.md", "After",
                    ARCHIVE + "/specs/account/spec.md", DELTA));

            // Act
            final List<PriorSpec> priors = fetch(head, List.of(delta("2026-10-02-edit", "account", "MODIFIED")));

            // Assert
            assertThat(priors).extracting(PriorSpec::content).containsExactly("Before");
        }

        @Test
        @DisplayName("Should record unavailable when no commit, no parent or a missing file")
        void recordsDefinitiveUnavailability() {
            // Arrange
            final Map<String, String> files = new HashMap<>();
            files.put("openspec/changes/archive/2026-10-02-root/specs/account/spec.md", DELTA);
            remote.commit("refs/heads/main", files);
            files.put("openspec/changes/archive/2026-10-03-gone/specs/account/spec.md", DELTA);
            final String head = remote.commit("refs/heads/main", files);

            // Act
            final List<PriorSpec> priors = fetch(head, List.of(
                    delta("2026-10-01-none", "account", "MODIFIED"), delta("2026-10-02-root", "account", "MODIFIED"),
                    delta("2026-10-03-gone", "account", "REMOVED")));

            // Assert
            assertThat(priors).hasSize(3).allSatisfy(prior -> assertThat(prior.available()).isFalse());
        }

        @Test
        @DisplayName("Should reuse what an earlier snapshot saved without reading the Git cache")
        void reusesKnownPriors() {
            // Arrange
            final PriorSpec known = new PriorSpec("2026-10-02-edit", "specs/account/spec.md", true, "Saved", "h",
                    "b".repeat(40));
            when(priorSpecs.findAllKnown(project, 7L))
                    .thenReturn(List.of(new OpenSpecSnapshotPriorSpec(mock(OpenSpecSnapshot.class), known)));

            // Act
            final List<PriorSpec> priors = service.fetch(project, 7L, "app", 42, "acme", "specs", "a".repeat(40),
                    List.of(delta("2026-10-02-edit", "account", "MODIFIED")));

            // Assert
            assertThat(priors).containsExactly(known);
        }

        @Test
        @DisplayName("Should store nothing when the cache is unavailable so the next sync retries")
        void defersWhenCacheMissing() {
            // Act
            final List<PriorSpec> priors = service.fetch(project, 7L, "app", 42, "acme", "specs", "a".repeat(40),
                    List.of(delta("2026-10-02-edit", "account", "MODIFIED")));

            // Assert
            assertThat(priors).isEmpty();
        }

        @Test
        @DisplayName("Should store nothing when the selected commit is missing from the cache")
        void defersWhenCommitMissing() {
            // Arrange
            remote.commit("refs/heads/main", Map.of("openspec/specs/account/spec.md", "Before"));

            // Act
            final List<PriorSpec> priors = fetch("c".repeat(40), List.of(delta("2026-10-02-edit", "account", "MODIFIED")));

            // Assert
            assertThat(priors).isEmpty();
        }

        @Test
        @DisplayName("Should read at most the per-sync archive limit and defer the rest")
        void capsArchivesPerSync() {
            // Arrange
            final String head = remote.commit("refs/heads/main", Map.of("openspec/specs/account/spec.md", "Now"));
            final List<ImportedFile> imported = new ArrayList<>();
            for (int index = 0; index < OpenSpecPriorSpecImportService.MAX_ARCHIVES_PER_SYNC + 5; index++) {
                imported.add(delta("2026-10-01-change-%03d".formatted(index), "account", "MODIFIED"));
            }

            // Act
            final List<PriorSpec> priors = fetch(head, imported);

            // Assert
            assertThat(priors).hasSize(OpenSpecPriorSpecImportService.MAX_ARCHIVES_PER_SYNC);
        }
    }
}
