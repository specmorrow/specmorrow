package com.specmorrow.openspec;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.openspec.entity.OpenSpecSnapshot;
import com.specmorrow.openspec.entity.SpecRequirement;
import com.specmorrow.openspec.repository.OpenSpecSnapshotRepository;
import com.specmorrow.openspec.repository.SpecCapabilityRepository;
import com.specmorrow.openspec.repository.SpecIndexCompleteRepository;
import com.specmorrow.openspec.repository.SpecRequirementRefRepository;
import com.specmorrow.openspec.repository.SpecRequirementRepository;
import com.specmorrow.openspec.service.BaselineIndexBackfill;
import com.specmorrow.openspec.service.BaselineIndexService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("SpecIndexTest")
class SpecIndexTest extends BaseIntegrationTest {
    @MockitoBean
    GitHubInstallationTokenService tokens;

    @MockitoSpyBean
    BaselineIndexService indexService;

    @Autowired
    OpenSpecSnapshotRepository snapshots;

    @Autowired
    SpecCapabilityRepository capabilities;

    @Autowired
    SpecRequirementRepository requirements;

    @Autowired
    SpecRequirementRefRepository references;

    @Autowired
    SpecIndexCompleteRepository complete;

    @Autowired
    BaselineIndexBackfill backfill;

    private static Map<String, String> baseline(final String marker) {
        return Map.of(
                "openspec/specs/mem/policy/spec.md",
                "---\nsidebar_label: Policy\n---\n\n## Purpose\n\nPolicies " + marker + ".\n\n## Requirements\n\n"
                        + "### Requirement: `MEM-PO-0001` Policy is active\n\nDepends on SE-AC-0004 and XX-YY-0099.\n\n"
                        + "#### Scenario: Active\n- **WHEN** a\n- **THEN** b\n\n"
                        + "### Requirement: Plain heading\n\nNo id.\n\n```\n### Requirement: Example only\n```\n",
                "openspec/specs/se/access/spec.md",
                "## Requirements\n\n### Requirement: `SE-AC-0004` Access is checked\n\nText " + marker + ".\n",
                "openspec/changes/demo/specs/mem/policy/spec.md",
                "## ADDED Requirements\n\n### Requirement: `MEM-PO-0099` Not baseline\n\nText.\n");
    }

    private String ref;
    private String owner;

    private String connect(final Map<String, String> files) throws Exception {
        final String sha = GitHubITestFixture.stubRepository(files);
        when(tokens.token(eq("test-app"), eq(123L), any(), any())).thenReturn("integration-token");
        owner = subject();
        ref = projects().createOwnedProject(owner);
        projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null)
                .andExpect(status().isOk());
        return sha;
    }

    private OpenSpecSnapshot snapshot(final String sha) {
        return snapshots.findAll().stream()
                .filter(snapshot -> snapshot.getSourceCommitSha().equals(sha))
                .findFirst()
                .orElseThrow();
    }

    @Nested
    @DisplayName("indexOnSave")
    class IndexOnSave {
        @Test
        @DisplayName("Should make a saved snapshot queryable by requirement, with references and a completeness marker")
        void indexesSavedSnapshot() throws Exception {
            // Arrange / Act
            final String sha = connect(baseline(UUID.randomUUID().toString()));

            // Assert
            final OpenSpecSnapshot snapshot = snapshot(sha);
            assertThat(complete.existsBySnapshotId(snapshot.getId())).isTrue();
            assertThat(capabilities.findAllBySnapshotIdOrderByPathAsc(snapshot.getId()))
                    .extracting("path", "sidebarLabel", "requirementCount")
                    .containsExactly(
                            org.assertj.core.groups.Tuple.tuple("mem/policy", "Policy", 2),
                            org.assertj.core.groups.Tuple.tuple("se/access", null, 1));
            final List<SpecRequirement> rows =
                    requirements.findAllBySnapshotIdOrderByCapabilityPathAscOrdinalAsc(snapshot.getId());
            assertThat(rows).extracting(SpecRequirement::getRequirementKey)
                    .containsExactly("MEM-PO-0001", "mem/policy#plain heading", "SE-AC-0004");
            assertThat(rows.get(0).getScenarios()).contains("\"name\":\"Active\"");
            assertThat(references.findAllBySnapshotId(snapshot.getId()))
                    .extracting("fromRequirement", "toRequirement")
                    .containsExactly(org.assertj.core.groups.Tuple.tuple("MEM-PO-0001", "SE-AC-0004"));
        }

        @Test
        @DisplayName("Should keep serving the previous indexed baseline when indexing a newer snapshot fails")
        void failedIndexingKeepsPreviousBaseline() throws Exception {
            // Arrange
            final String first = connect(baseline(UUID.randomUUID().toString()));
            final String second = GitHubITestFixture.remote().commit("refs/heads/main", baseline(UUID.randomUUID().toString()));
            GitHubITestFixture.head(second);
            doThrow(new IllegalStateException("forced parser failure")).when(indexService).indexIfMissing(any(), any());

            // Act
            int httpStatus;
            try {
                httpStatus = openSpecs().syncOpenSpecSnapshot(ref, owner, null).andReturn().getResponse().getStatus();
            } catch (final Exception failure) {
                httpStatus = 500;
            }

            // Assert
            assertThat(httpStatus).isGreaterThanOrEqualTo(400);
            assertThat(snapshots.findAll()).noneMatch(snapshot -> snapshot.getSourceCommitSha().equals(second));
            assertThat(complete.existsBySnapshotId(snapshot(first).getId())).isTrue();
        }
    }

    @Nested
    @DisplayName("backfill")
    class Backfill {
        @Test
        @DisplayName("Should index a snapshot saved before the index existed once, and skip it on a second run")
        void indexesOnceThenSkips() throws Exception {
            // Arrange
            final String sha = connect(baseline(UUID.randomUUID().toString()));
            final OpenSpecSnapshot snapshot = snapshot(sha);
            complete.deleteAll(complete.findAll().stream().filter(c -> c.getSnapshotId() == snapshot.getId()).toList());
            references.deleteAll(references.findAllBySnapshotId(snapshot.getId()));
            requirements.deleteAll(requirements.findAllBySnapshotIdOrderByCapabilityPathAscOrdinalAsc(snapshot.getId()));
            capabilities.deleteAll(capabilities.findAllBySnapshotIdOrderByPathAsc(snapshot.getId()));

            // Act
            final int first = backfill.backfill();
            final int second = backfill.backfill();

            // Assert
            assertThat(first).isGreaterThanOrEqualTo(1);
            assertThat(second).isZero();
            assertThat(complete.existsBySnapshotId(snapshot.getId())).isTrue();
            assertThat(requirements.findAllBySnapshotIdOrderByCapabilityPathAscOrdinalAsc(snapshot.getId())).hasSize(3);
        }
    }
}
