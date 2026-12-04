package com.specmorrow.openspec;

import java.util.Map;

import com.specmorrow.infra.configuration.github.GitTestRemote;

/**
 * Two commits on main: the root commit holds the earlier baseline and an archived change it introduced, so that
 * archive has no parent; the head adds a second archived change whose parent is the root commit.
 */
public final class PriorSpecITestFixture {
    public static final String ARCHIVE = "2026-10-02-edit";
    public static final String NO_HISTORY = "2026-10-03-orphan";
    public static final String BEFORE = "### Requirement: Imported\n\nThe system SHALL import the earlier spec.\n";
    public static final String ARCHIVE_FOLDER = "openspec/changes/archive/" + ARCHIVE;
    private static final String DELTA =
            "## MODIFIED Requirements\n\n### Requirement: Imported\n\nThe system SHALL import this spec.\n";
    private static final Map<String, String> ROOT = Map.of(
            "openspec/specs/project/spec.md", BEFORE,
            "openspec/changes/archive/" + NO_HISTORY + "/specs/project/spec.md", DELTA);
    private static final Map<String, String> HEAD = Map.of(
            "openspec/specs/project/spec.md", "### Requirement: Imported\n\nThe system SHALL import this spec.\n",
            "openspec/changes/archive/" + NO_HISTORY + "/specs/project/spec.md", DELTA,
            ARCHIVE_FOLDER + "/specs/project/spec.md", DELTA);
    /** The commit whose baseline is the archive's prior spec. */
    public static final String PARENT;
    /** The imported head commit. */
    public static final String SHA;

    static {
        final GitTestRemote probe = GitTestRemote.create(GitHubITestFixture.REMOTES.resolveSibling("probe"), "acme", "specs");
        PARENT = probe.commit("refs/heads/main", ROOT);
        SHA = probe.commit("refs/heads/main", HEAD);
    }

    private PriorSpecITestFixture() { }

    public static String stubRepository() {
        GitHubITestFixture.stubRepository(ROOT);
        final String head = GitHubITestFixture.remote().commit("refs/heads/main", HEAD);
        GitHubITestFixture.head(head);
        return head;
    }

    /**
     * Replaces main with an unrelated commit of the same files, so a fresh history read would find the archive in a
     * root commit and report it unavailable. Returns the new head.
     */
    public static String rewriteHistory() {
        final String head = GitHubITestFixture.remote().commit(java.util.List.of(),
                Map.of("README.md", "rewritten\n", "openspec/specs/project/spec.md", HEAD.get("openspec/specs/project/spec.md"),
                        "openspec/changes/archive/" + NO_HISTORY + "/specs/project/spec.md", DELTA,
                        ARCHIVE_FOLDER + "/specs/project/spec.md", DELTA));
        GitHubITestFixture.remote().ref("refs/heads/main", head);
        GitHubITestFixture.head(head);
        return head;
    }
}
