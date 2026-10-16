package com.specmorrow.openspec;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

/** Open PRs whose base-repository head refs ({@code refs/pull/N/head}) point at {@link #head()}. */
public final class PullRequestITestFixture {
    private static final Set<Long> OPENED = new TreeSet<>();
    private static String head;
    private static String remote;

    private PullRequestITestFixture() { }

    /** The current PR head; the baseline commit until {@link #delta} replaces it. */
    public static String head() {
        reset();
        return head;
    }

    public static String metadata(final long number, final boolean draft, final String state, final boolean merged) {
        return """
                {"number":%d,"title":"Spec change %d","html_url":"https://github.com/acme/specs/pull/%d",
                "draft":%s,"state":"%s","merged":%s,"updated_at":"2026-10-16T10:00:00Z",
                "head":{"sha":"%s","ref":"change","repo":{"id":1234,"name":"specs","owner":{"login":"acme"}}},
                "base":{"ref":"main"}}
                """.formatted(number, number, number, draft, state, merged, head());
    }

    public static void open(final long number, final boolean draft) {
        reset();
        OPENED.add(number);
        GitHubITestFixture.remote().ref("refs/pull/" + number + "/head", head);
        stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls"))
                .withQueryParam("page", equalTo("1"))
                .willReturn(okJson("[" + metadata(number, draft, "open", false) + "]")));
        stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls/" + number))
                .willReturn(okJson(metadata(number, draft, "open", false))));
        files(number, "[{\"filename\":\"openspec/changes/demo/proposal.md\"}]");
    }

    public static void detail(final long number, final String state, final boolean merged) {
        stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls/" + number))
                .willReturn(okJson(metadata(number, false, state, merged))));
    }

    public static void files(final long number, final String content) {
        stubFor(get(urlPathEqualTo("/repos/acme/specs/pulls/" + number + "/files"))
                .willReturn(okJson(content)));
    }

    /**
     * Commits a PR head whose only file is the demo change's account delta, moves every opened PR's head ref to it
     * and returns its SHA. Metadata built afterwards carries the new head.
     */
    public static String delta(final String content) {
        return commit(Map.of("openspec/changes/demo/specs/account/spec.md", content));
    }

    /** As {@link #delta}, with {@code files} as the PR head's only files. */
    public static String commit(final Map<String, String> files) {
        reset();
        head = GitHubITestFixture.remote().commit(List.of(), files);
        OPENED.forEach(number -> GitHubITestFixture.remote().ref("refs/pull/" + number + "/head", head));
        return head;
    }

    /** Points PR {@code number}'s head ref at {@code sha} without changing its metadata. */
    public static void ref(final long number, final String sha) {
        GitHubITestFixture.remote().ref("refs/pull/" + number + "/head", sha);
    }

    /** Forgets PR state whenever a test has recreated the remote. */
    private static void reset() {
        final String current = GitHubITestFixture.remote().path().toString() + System.identityHashCode(GitHubITestFixture.remote());
        if (!current.equals(remote)) {
            remote = current;
            OPENED.clear();
            head = GitHubITestFixture.remote().tip("refs/heads/main");
        }
    }
}
