package com.specmorrow.openspec;

import java.nio.file.Path;
import java.util.Map;

import com.specmorrow.dto.GitHubConnectionRequest;
import com.specmorrow.infra.configuration.github.GitTestRemote;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

/**
 * GitHub REST metadata comes from WireMock; source comes from a local bare remote served over {@code file://}
 * (application-itest.yaml {@code specmorrow.git.base-url}), exactly as the backend reads it in production.
 */
public final class GitHubITestFixture {
    public static final Path REMOTES = Path.of(System.getProperty("user.dir"), "build", "itest-git", "remotes");
    public static final Map<String, String> FILES = Map.of(
            "openspec/specs/project/spec.md", "### Requirement: Imported\n\nThe system SHALL import this spec.\n",
            "openspec/changes/demo/proposal.md", "## Why\n\nDemo change.\n");
    /** Commit SHAs are deterministic, so the baseline's SHA is known before any test builds its remote. */
    public static final String SHA = probe(FILES);
    private static GitTestRemote remote;

    private GitHubITestFixture() { }

    public static GitHubConnectionRequest request() {
        return new GitHubConnectionRequest("test-app", "acme", "specs");
    }

    public static String stubRepository() {
        return stubRepository(FILES);
    }

    /** Recreates acme/specs with one commit holding {@code files} on main and points GitHub metadata at it. */
    public static String stubRepository(final Map<String, ?> files) {
        remote = GitTestRemote.create(REMOTES, "acme", "specs");
        final String sha = remote.commit("refs/heads/main", files);
        stubFor(get(urlPathEqualTo("/repos/acme/specs"))
                .willReturn(okJson("{\"id\":1234,\"default_branch\":\"main\"}")));
        head(sha);
        return sha;
    }

    /** Points GitHub's default-branch head at {@code sha}. */
    public static void head(final String sha) {
        stubFor(get(urlPathEqualTo("/repos/acme/specs/commits"))
                .withQueryParam("sha", equalTo("main"))
                .willReturn(okJson("[{\"sha\":\"" + sha + "\"}]")));
    }

    /** The acme/specs remote of the current test. */
    public static GitTestRemote remote() {
        return remote;
    }

    /** The SHA a fresh remote would give one commit of {@code files}. */
    public static String probe(final Map<String, ?> files) {
        return GitTestRemote.create(REMOTES.resolveSibling("probe"), "acme", "specs").commit("refs/heads/main", files);
    }
}
