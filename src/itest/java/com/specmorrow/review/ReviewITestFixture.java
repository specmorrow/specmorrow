package com.specmorrow.review;

import java.util.Map;

import com.specmorrow.openspec.GitHubITestFixture;

public final class ReviewITestFixture {
    public static final String DELTA = "## Notes\n### Requirement: Ignored\n## ADDED Requirements\n```\n### Requirement: Example\n```\n### Requirement: First\nThe system SHALL work.\n#### Scenario: Works\n### Requirement: Second\nThe system SHALL also work.\n";
    public static final String PATH = "changes/demo/specs/project/spec.md";
    /** The SHA of a repository holding {@link #DELTA}. */
    public static final String SHA = GitHubITestFixture.probe(files(DELTA));

    private ReviewITestFixture() { }

    public static final String REASON = "Needs a measurable outcome";

    /** A valid decision body; change requests and rejections carry {@link #REASON} as SP-RV-0010 requires. */
    public static String decision(final String requirement, final String decision) {
        return decision(requirement, decision, "APPROVED".equals(decision) ? null : REASON);
    }

    public static String decision(final String requirement, final String decision, final String reason) {
        return "{\"path\":\"" + PATH + "\",\"requirement\":\"" + requirement + "\",\"decision\":\"" + decision + "\""
                + (reason == null ? "" : ",\"reason\":\"" + reason + "\"") + "}";
    }

    /** Recreates the repository with {@code delta} as the demo change and an archived copy; returns its SHA. */
    public static String stubRepository(final String delta) {
        return GitHubITestFixture.stubRepository(files(delta));
    }

    /**
     * Recreates the repository with a demo change whose {@code First} heading repeats in a MODIFIED section and a second
     * {@code billing} capability; returns its SHA.
     */
    public static String stubRepositoryWithRepeatedHeadingAndSecondCapability() {
        final Map<String, String> files = new java.util.HashMap<>(files(DELTA + "## MODIFIED Requirements\n### Requirement: First\nThe system SHALL work better.\n"));
        files.put("openspec/changes/demo/specs/billing/spec.md", "## ADDED Requirements\n### Requirement: Invoice\nThe system SHALL bill.\n");
        return GitHubITestFixture.stubRepository(files);
    }

    private static Map<String, String> files(final String delta) {
        return Map.of("openspec/specs/project/spec.md", "### Requirement: Imported\n\nThe system SHALL import this spec.\n",
                "openspec/" + PATH, delta,
                "openspec/changes/archive/old/specs/project/spec.md", delta);
    }
}
