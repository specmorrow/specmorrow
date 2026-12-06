package com.specmorrow.openspec;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.openspec.exception.InvalidKnowledgeRequestException;
import com.specmorrow.openspec.exception.NoIndexedBaselineException;
import com.specmorrow.openspec.service.ConflictCheckService;
import com.specmorrow.openspec.service.OpenChangesQueryService;
import com.specmorrow.openspec.service.SpecKnowledgeQueryService;
import com.specmorrow.project.exception.ProjectNotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Service-level tests of SP-K-0003 to SP-K-0011 and SP-K-0018 against a real index built by a real sync. */
@DisplayName("SpecKnowledgeServicesTest")
class SpecKnowledgeServicesTest extends BaseIntegrationTest {
    private static final String POLICY = "mem/policy";

    @MockitoBean
    GitHubInstallationTokenService tokens;

    @Autowired
    SpecKnowledgeQueryService knowledge;

    @Autowired
    OpenChangesQueryService openChanges;

    @Autowired
    ConflictCheckService conflicts;

    private String ref;
    private String owner;
    private String commit;

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    private static Map<String, String> baseline() {
        final Map<String, String> files = new HashMap<>();
        files.put("openspec/specs/mem/policy/spec.md",
                "## Purpose\n\nPolicies of the " + UUID.randomUUID() + " scheme.\n\n## Requirements\n\n"
                        + "### Requirement: `MEM-PO-0001` Benefit accumulation applies per member\n\n"
                        + "Benefit accumulation SHALL be tracked per member. See SE-AC-0004.\n\n"
                        + "#### Scenario: Tracked\n- **WHEN** a claim is paid\n- **THEN** the total grows\n\n"
                        + "### Requirement: `MEM-PO-0010` Policy lookups are checked\n\nDepends on SE-AC-0004.\n");
        files.put("openspec/specs/se/access/spec.md",
                "## Requirements\n\n### Requirement: `SE-AC-0004` Access is checked\n\nEvery read SHALL be checked.\n\n"
                        + "#### Scenario: Denied\n- **WHEN** no access\n- **THEN** refused\n");
        files.put("openspec/specs/ri/exposure/spec.md",
                "## Requirements\n\n### Requirement: `RI-EX-0001` Exposure is answerable as at a date\n\nText one.\n\n"
                        + "### Requirement: `RI-EX-0002` Exposure is summed\n\nText two.\n");
        final StringBuilder big = new StringBuilder("## Purpose\n\nA very large capability.\n\n## Requirements\n\n");
        for (int i = 1; i <= 40; i++) {
            big.append("### Requirement: `BIG-CA-%04d` Sprawling requirement %d\n\n".formatted(i, i))
                    .append(("Sprawling text " + i + " ").repeat(400)).append("\n\n");
        }
        files.put("openspec/specs/big/cap/spec.md", big.toString());
        return files;
    }

    private void connect() throws Exception {
        commit = GitHubITestFixture.stubRepository(baseline());
        when(tokens.token(eq("test-app"), eq(123L), any(), any())).thenReturn("integration-token");
        owner = subject();
        ref = projects().createOwnedProject(owner);
        projects().connectGitHubRepository(ref, owner, true, GitHubITestFixture.request(), null)
                .andExpect(status().isOk());
    }

    private void asAdministrator(final String subject) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                subject, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
    }

    @Nested
    @DisplayName("access")
    class Access {
        @Test
        @DisplayName("Should answer a member from the latest baseline and report its source commit")
        void memberQueries() throws Exception {
            // Arrange
            connect();

            // Act
            final SpecKnowledgeQueryService.Catalogue catalogue = knowledge.catalogue(ref, owner);

            // Assert
            assertThat(catalogue.baselineCommit()).isEqualTo(commit);
        }

        @Test
        @DisplayName("Should give a non-member the same error as for a project that does not exist")
        void nonDisclosing() throws Exception {
            // Arrange
            connect();
            final String stranger = subject();

            // Act / Assert
            assertThatThrownBy(() -> knowledge.catalogue(ref, stranger)).isInstanceOf(ProjectNotFoundException.class)
                    .hasMessage(catchMessage(() -> knowledge.catalogue("no-such-project", stranger)));
        }

        @Test
        @DisplayName("Should say that no baseline is available instead of returning an empty result")
        void noBaseline() throws Exception {
            // Arrange
            final String lonely = subject();
            final String lonelyRef = projects().createOwnedProject(lonely);

            // Act / Assert
            assertThatThrownBy(() -> knowledge.catalogue(lonelyRef, lonely)).isInstanceOf(NoIndexedBaselineException.class);
        }
    }

    @Nested
    @DisplayName("listProjects")
    class ListProjects {
        @Test
        @DisplayName("Should list a member's projects in name order with their baseline commit, and a project without baseline with a note")
        void memberList() throws Exception {
            // Arrange
            connect();
            final String second = projects().createOwnedProject(owner);

            // Act
            final List<SpecKnowledgeQueryService.ProjectEntry> entries = knowledge.listProjects(owner, false);

            // Assert
            assertThat(entries).extracting(SpecKnowledgeQueryService.ProjectEntry::ref).containsExactlyInAnyOrder(ref, second);
            assertThat(entries).extracting(entry -> entry.name().toLowerCase()).isSorted();
            assertThat(entries).allMatch(SpecKnowledgeQueryService.ProjectEntry::member);
            assertThat(entries).filteredOn(entry -> entry.ref().equals(ref)).singleElement()
                    .extracting(SpecKnowledgeQueryService.ProjectEntry::baselineCommit).isEqualTo(commit);
            assertThat(entries).filteredOn(entry -> entry.ref().equals(second)).singleElement()
                    .satisfies(entry -> {
                        assertThat(entry.baselineCommit()).isNull();
                        assertThat(entry.note()).contains("No baseline");
                    });
        }

        @Test
        @DisplayName("Should show an administrator who joined nothing every project, marked as not joined")
        void administratorList() throws Exception {
            // Arrange
            connect();
            final String admin = subject();
            asAdministrator(admin);

            // Act
            final List<SpecKnowledgeQueryService.ProjectEntry> entries = knowledge.listProjects(admin, true);

            // Assert
            assertThat(entries).extracting(SpecKnowledgeQueryService.ProjectEntry::ref).contains(ref);
            assertThat(entries).noneMatch(SpecKnowledgeQueryService.ProjectEntry::member);
        }

        @Test
        @DisplayName("Should not reveal projects the caller cannot access")
        void hidesOthers() throws Exception {
            // Arrange
            connect();
            final String stranger = subject();
            final String mine = projects().createOwnedProject(stranger);

            // Act
            final List<SpecKnowledgeQueryService.ProjectEntry> entries = knowledge.listProjects(stranger, false);

            // Assert
            assertThat(entries).extracting(SpecKnowledgeQueryService.ProjectEntry::ref).containsExactly(mine);
        }
    }

    @Nested
    @DisplayName("catalogue")
    class Catalogue {
        @Test
        @DisplayName("Should list every capability in path order with purpose summary and requirement count")
        void listsCapabilities() throws Exception {
            // Arrange
            connect();

            // Act
            final SpecKnowledgeQueryService.Catalogue catalogue = knowledge.catalogue(ref, owner);

            // Assert
            assertThat(catalogue.capabilities()).extracting(SpecKnowledgeQueryService.CapabilityEntry::path)
                    .containsExactly("big/cap", POLICY, "ri/exposure", "se/access");
            assertThat(catalogue.capabilities().getFirst().requirementCount()).isEqualTo(40);
            assertThat(catalogue.capabilities().get(1).purpose()).startsWith("Policies of the");
        }
    }

    @Nested
    @DisplayName("search")
    class Search {
        @Test
        @DisplayName("Should return matching requirements by relevance without scenarios, at most 10 by default")
        void searchesWords() throws Exception {
            // Arrange
            connect();

            // Act
            final SpecKnowledgeQueryService.SearchResult result = knowledge.search(ref, owner, "benefit accumulation", null, null);

            // Assert
            assertThat(result.results()).extracting(SpecKnowledgeQueryService.RequirementView::id).first().isEqualTo("MEM-PO-0001");
            assertThat(result.results()).allMatch(view -> view.scenarios() == null);
            assertThat(knowledge.search(ref, owner, "sprawling", null, null).results()).hasSize(10);
        }

        @Test
        @DisplayName("Should cap the result count at 25")
        void capsLimit() throws Exception {
            // Arrange
            connect();

            // Act / Assert
            assertThat(knowledge.search(ref, owner, "sprawling", null, 100).results()).hasSize(25);
        }

        @Test
        @DisplayName("Should rank an exact requirement ID first")
        void exactIdFirst() throws Exception {
            // Arrange
            connect();

            // Act
            final SpecKnowledgeQueryService.SearchResult result = knowledge.search(ref, owner, "RI-EX-0002", null, null);

            // Assert
            assertThat(result.results().getFirst().id()).isEqualTo("RI-EX-0002");
        }

        @Test
        @DisplayName("Should return only requirements under the capability prefix")
        void narrowsByPrefix() throws Exception {
            // Arrange
            connect();

            // Act
            final SpecKnowledgeQueryService.SearchResult result = knowledge.search(ref, owner, "checked", "mem/", null);

            // Assert
            assertThat(result.results()).isNotEmpty().allMatch(view -> view.capability().startsWith("mem/"));
        }
    }

    @Nested
    @DisplayName("getRequirements")
    class GetRequirements {
        @Test
        @DisplayName("Should return a known requirement in full and report an unknown one individually")
        void oneUnknown() throws Exception {
            // Arrange
            connect();

            // Act
            final SpecKnowledgeQueryService.RequirementsResult result = knowledge.getRequirements(ref, owner,
                    List.of(new SpecKnowledgeQueryService.RequirementRef("MEM-PO-0001", null, null),
                            new SpecKnowledgeQueryService.RequirementRef("NO-SUCH-0001", null, null)), false);

            // Assert
            assertThat(result.found()).singleElement().satisfies(view -> {
                assertThat(view.id()).isEqualTo("MEM-PO-0001");
                assertThat(view.scenarios()).extracting("name").containsExactly("Tracked");
            });
            assertThat(result.notFound()).containsExactly("NO-SUCH-0001");
        }

        @Test
        @DisplayName("Should omit scenarios for a caller who holds only the external reviewer role")
        void redactsScenarios() throws Exception {
            // Arrange
            connect();

            // Act
            final SpecKnowledgeQueryService.RequirementsResult result = knowledge.getRequirements(ref, owner,
                    List.of(new SpecKnowledgeQueryService.RequirementRef("MEM-PO-0001", null, null)), true);

            // Assert
            assertThat(result.found().getFirst().scenarios()).isNull();
            assertThat(result.found().getFirst().text()).contains("Benefit accumulation SHALL");
        }

        @Test
        @DisplayName("Should reject a request for more than 20 requirements")
        void limitsKeys() throws Exception {
            // Arrange
            connect();
            final List<SpecKnowledgeQueryService.RequirementRef> many = java.util.stream.IntStream.range(0, 21)
                    .mapToObj(i -> new SpecKnowledgeQueryService.RequirementRef("X-Y-%04d".formatted(i), null, null)).toList();

            // Act / Assert
            assertThatThrownBy(() -> knowledge.getRequirements(ref, owner, many, false))
                    .isInstanceOf(InvalidKnowledgeRequestException.class);
        }
    }

    @Nested
    @DisplayName("readSpec")
    class ReadSpec {
        @Test
        @DisplayName("Should read the largest capability in parts that each stay within the limit and cover everything")
        void readsInParts() throws Exception {
            // Arrange
            connect();

            // Act
            final SpecKnowledgeQueryService.SpecResult first = knowledge.readSpec(ref, owner, "big/cap", null, false);
            final SpecKnowledgeQueryService.SpecResult second = knowledge.readSpec(ref, owner, "big/cap", first.next(), false);

            // Assert
            assertThat(first.purpose()).isEqualTo("A very large capability.");
            assertThat(first.partial()).isTrue();
            assertThat(first.next()).isEqualTo(first.requirements().size());
            assertThat(first.requirements().stream().mapToInt(view -> view.text().length()).sum()).isLessThanOrEqualTo(100_000);
            assertThat(first.requirements().getFirst().id()).isEqualTo("BIG-CA-0001");
            assertThat(second.requirements().getFirst().id()).isEqualTo("BIG-CA-%04d".formatted(first.next() + 1));
            assertThat(first.requirements().size() + second.requirements().size()).isGreaterThan(first.requirements().size());
        }
    }

    @Nested
    @DisplayName("related")
    class Related {
        @Test
        @DisplayName("Should return direct neighbours with text and further ones with only ID, capability, title and distance")
        void depthTwo() throws Exception {
            // Arrange
            connect();

            // Act
            final SpecKnowledgeQueryService.RelatedResult result = knowledge.related(ref, owner, "SE-AC-0004", 2, false);

            // Assert
            assertThat(result.related()).extracting(SpecKnowledgeQueryService.Neighbor::id)
                    .containsExactlyInAnyOrder("MEM-PO-0001", "MEM-PO-0010");
            assertThat(result.related()).allMatch(neighbour -> neighbour.distance() == 1 && neighbour.text() != null);
            final SpecKnowledgeQueryService.RelatedResult fromLeaf = knowledge.related(ref, owner, "MEM-PO-0001", 2, false);
            assertThat(fromLeaf.related()).extracting(SpecKnowledgeQueryService.Neighbor::id)
                    .containsExactlyInAnyOrder("SE-AC-0004", "MEM-PO-0010");
            assertThat(fromLeaf.related()).filteredOn(neighbour -> neighbour.distance() == 2).singleElement()
                    .satisfies(neighbour -> assertThat(neighbour.text()).isNull());
        }

        @Test
        @DisplayName("Should reject a depth above 2")
        void rejectsDepthThree() throws Exception {
            // Arrange
            connect();

            // Act / Assert
            assertThatThrownBy(() -> knowledge.related(ref, owner, "SE-AC-0004", 3, false))
                    .isInstanceOf(InvalidKnowledgeRequestException.class);
        }
    }

    @Nested
    @DisplayName("openChanges")
    class OpenChanges {
        @Test
        @DisplayName("Should list open pull requests with the requirements they touch, and filter by requirement")
        void listsAndFilters() throws Exception {
            // Arrange
            connect();
            PullRequestITestFixture.commit(Map.of("openspec/changes/demo/specs/ri/exposure/spec.md",
                    "## MODIFIED Requirements\n\n### Requirement: `RI-EX-0001` Exposure is answerable as at a date\n\nChanged.\n"));
            PullRequestITestFixture.open(42, false);
            PullRequestITestFixture.files(42, "[{\"filename\":\"openspec/changes/demo/specs/ri/exposure/spec.md\"}]");
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());

            // Act
            final List<OpenChangesQueryService.OpenChange> all = openChanges.openChanges(ref, owner, null);
            final List<OpenChangesQueryService.OpenChange> filtered = openChanges.openChanges(ref, owner, "RI-EX-0001");
            final List<OpenChangesQueryService.OpenChange> none = openChanges.openChanges(ref, owner, "RI-EX-0002");

            // Assert
            assertThat(all).singleElement().satisfies(change -> {
                assertThat(change.number()).isEqualTo(42);
                assertThat(change.analysable()).isTrue();
                assertThat(change.touches()).extracting(OpenChangesQueryService.Touch::requirement).containsExactly("RI-EX-0001");
            });
            assertThat(filtered).hasSize(1);
            assertThat(none).isEmpty();
        }
    }

    @Nested
    @DisplayName("checkConflicts")
    class CheckConflicts {
        private ConflictCheckService.Result draft(final String delta) {
            return conflicts.checkDraft(ref, owner, List.of(new ConflictCheckService.Draft(POLICY, delta)));
        }

        private List<ConflictCheckService.Kind> kinds(final ConflictCheckService.Result result) {
            return result.findings().stream().map(ConflictCheckService.Finding::kind).toList();
        }

        @Test
        @DisplayName("Should report a modified requirement the baseline does not define as an unknown target")
        void unknownTarget() throws Exception {
            // Arrange
            connect();

            // Act
            final ConflictCheckService.Result result =
                    draft("## MODIFIED Requirements\n\n### Requirement: `MEM-PO-0777` Ghost\n\nText.\n");

            // Assert
            assertThat(result.findings()).singleElement().satisfies(finding -> {
                assertThat(finding.kind()).isEqualTo(ConflictCheckService.Kind.UNKNOWN_TARGET);
                assertThat(finding.requirement()).isEqualTo("MEM-PO-0777");
                assertThat(finding.capability()).isEqualTo(POLICY);
            });
            assertThat(result.blocked()).isTrue();
        }

        @Test
        @DisplayName("Should report an added requirement that already exists")
        void alreadyExists() throws Exception {
            // Arrange
            connect();

            // Act
            final ConflictCheckService.Result result =
                    draft("## ADDED Requirements\n\n### Requirement: `MEM-PO-0001` Again\n\nText.\n");

            // Assert
            assertThat(kinds(result)).contains(ConflictCheckService.Kind.ALREADY_EXISTS);
        }

        @Test
        @DisplayName("Should report an ID that is defined in another capability, and an ID added twice")
        void duplicateIds() throws Exception {
            // Arrange
            connect();

            // Act
            final ConflictCheckService.Result elsewhere =
                    draft("## ADDED Requirements\n\n### Requirement: `SE-AC-0004` Copy\n\nText.\n");
            final ConflictCheckService.Result twice = draft("## ADDED Requirements\n\n"
                    + "### Requirement: `MEM-PO-0500` One\n\nText.\n\n### Requirement: `MEM-PO-0500` Two\n\nText.\n");

            // Assert
            assertThat(kinds(elsewhere)).contains(ConflictCheckService.Kind.DUPLICATE_ID);
            assertThat(kinds(twice)).contains(ConflictCheckService.Kind.DUPLICATE_ID);
        }

        @Test
        @DisplayName("Should report a mention of an ID that nothing defines")
        void danglingReference() throws Exception {
            // Arrange
            connect();

            // Act
            final ConflictCheckService.Result result =
                    draft("## ADDED Requirements\n\n### Requirement: `MEM-PO-0501` New\n\nNeeds ZZ-QQ-0042.\n");

            // Assert
            assertThat(result.findings()).singleElement().satisfies(finding -> {
                assertThat(finding.kind()).isEqualTo(ConflictCheckService.Kind.DANGLING_REFERENCE);
                assertThat(finding.evidence()).contains("ZZ-QQ-0042");
            });
        }

        @Test
        @DisplayName("Should report baseline requirements that depend on a removed requirement and are not in the change")
        void unaddressedDependent() throws Exception {
            // Arrange
            connect();

            // Act
            final ConflictCheckService.Result result = conflicts.checkDraft(ref, owner, List.of(new ConflictCheckService.Draft(
                    "se/access", "## REMOVED Requirements\n\n### Requirement: `SE-AC-0004` Access is checked\n\n**Reason**: gone\n")));

            // Assert
            assertThat(result.findings()).extracting(ConflictCheckService.Finding::requirement)
                    .containsExactly("MEM-PO-0001", "MEM-PO-0010");
            assertThat(kinds(result)).containsOnly(ConflictCheckService.Kind.UNADDRESSED_DEPENDENT);
            assertThat(result.blocked()).isFalse();
        }

        @Test
        @DisplayName("Should return no findings for a clean change and name the baseline it checked")
        void clean() throws Exception {
            // Arrange
            connect();

            // Act
            final ConflictCheckService.Result result = draft(
                    "## ADDED Requirements\n\n### Requirement: `MEM-PO-0600` Fresh\n\nMentions SE-AC-0004 only.\n");

            // Assert
            assertThat(result.findings()).isEmpty();
            assertThat(result.baselineCommit()).isEqualTo(commit);
        }

        @Test
        @DisplayName("Should give identical findings for the same input")
        void deterministic() throws Exception {
            // Arrange
            connect();
            final String delta = "## ADDED Requirements\n\n### Requirement: `MEM-PO-0001` A\n\nNeeds ZZ-QQ-0042 and ZZ-QQ-0043.\n\n"
                    + "## MODIFIED Requirements\n\n### Requirement: `MEM-PO-0888` B\n\nText.\n";

            // Act / Assert
            assertThat(draft(delta)).isEqualTo(draft(delta));
        }

        @Test
        @DisplayName("Should reject a draft larger than 256 KB without partial findings")
        void rejectsOversize() throws Exception {
            // Arrange
            connect();
            final String huge = "## ADDED Requirements\n\n### Requirement: Big\n\n" + "x".repeat(257 * 1024);

            // Act / Assert
            assertThatThrownBy(() -> draft(huge)).isInstanceOf(InvalidKnowledgeRequestException.class);
        }

        @Test
        @DisplayName("Should name another open pull request that modifies the same requirement")
        void concurrentChange() throws Exception {
            // Arrange
            connect();
            PullRequestITestFixture.commit(Map.of("openspec/changes/other/specs/ri/exposure/spec.md",
                    "## MODIFIED Requirements\n\n### Requirement: `RI-EX-0001` Exposure is answerable as at a date\n\nOther.\n"));
            PullRequestITestFixture.open(42, false);
            PullRequestITestFixture.files(42, "[{\"filename\":\"openspec/changes/other/specs/ri/exposure/spec.md\"}]");
            openSpecs().syncOpenSpecChangePullRequests(ref, owner, null).andExpect(status().isOk());

            // Act
            final ConflictCheckService.Result result = conflicts.checkDraft(ref, owner, List.of(new ConflictCheckService.Draft(
                    "ri/exposure",
                    "## MODIFIED Requirements\n\n### Requirement: `RI-EX-0001` Exposure is answerable as at a date\n\nMine.\n")));

            // Assert
            assertThat(result.findings()).singleElement().satisfies(finding -> {
                assertThat(finding.kind()).isEqualTo(ConflictCheckService.Kind.CONCURRENT_CHANGE);
                assertThat(finding.requirement()).isEqualTo("RI-EX-0001");
                assertThat(finding.pullRequest()).isEqualTo(42L);
                assertThat(finding.pullRequestTitle()).isEqualTo("Spec change 42");
            });
            assertThat(result.blocked()).isFalse();
        }
    }

    private static String catchMessage(final Runnable action) {
        try {
            action.run();
        } catch (final RuntimeException failure) {
            return failure.getMessage();
        }
        throw new AssertionError("expected a failure");
    }
}
