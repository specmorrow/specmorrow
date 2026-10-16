package com.specmorrow;

import java.util.function.BiFunction;

import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

public final class OpenSpecApiTestClient {
    private final MockMvc mvc;
    private final JsonMapper json;
    private final BiFunction<String, Boolean, JwtRequestPostProcessor> token;

    public OpenSpecApiTestClient(
            final MockMvc mvc,
            final JsonMapper json,
            final BiFunction<String, Boolean, JwtRequestPostProcessor> token) {
        this.mvc = mvc;
        this.json = json;
        this.token = token;
    }

    public ResultActions listOpenSpecSnapshots(final String ref, final String subject) throws Exception {
        return mvc.perform(
                get("/api/projects/{ref}/openspec/snapshots", ref)
                        .with(token.apply(subject, false)));
    }

    public ResultActions getOpenSpecSnapshot(final String ref, final String sha, final String subject)
            throws Exception {
        return getOpenSpecSnapshot(ref, sha, subject, false);
    }

    public ResultActions getOpenSpecSnapshot(
            final String ref, final String sha, final String subject, final boolean administrator)
            throws Exception {
        return mvc.perform(
                get("/api/projects/{ref}/openspec/snapshots/{commitSha}", ref, sha)
                        .with(token.apply(subject, administrator)));
    }

    public ResultActions getOpenSpecPriorSpecs(
            final String ref, final String sha, final String archive, final String subject, final boolean administrator)
            throws Exception {
        return mvc.perform(
                get("/api/projects/{ref}/openspec/snapshots/{commitSha}/archives/{archive}/prior-specs", ref, sha, archive)
                        .with(token.apply(subject, administrator)));
    }

    public ResultActions syncOpenSpecSnapshot(final String ref, final String subject, final String key)
            throws Exception {
        final MockHttpServletRequestBuilder request =
                post("/api/projects/{ref}/openspec/snapshots/sync", ref)
                        .with(token.apply(subject, false));
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        return mvc.perform(request);
    }
    public ResultActions listOpenSpecChangePullRequests(final String ref, final String subject, final boolean history) throws Exception {
        return listOpenSpecChangePullRequests(ref, subject, history, false);
    }

    public ResultActions listOpenSpecChangePullRequests(final String ref, final String subject, final boolean history,
            final boolean administrator) throws Exception {
        return mvc.perform(get("/api/projects/{ref}/openspec/pull-requests", ref)
                .param("includeHistory", Boolean.toString(history)).with(token.apply(subject, administrator)));
    }

    public ResultActions syncOpenSpecChangePullRequests(final String ref, final String subject, final String key) throws Exception {
        final MockHttpServletRequestBuilder request = post("/api/projects/{ref}/openspec/pull-requests/sync", ref).with(token.apply(subject, false));
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        return mvc.perform(request);
    }
    public ResultActions getOpenSpecPullRequestRevision(final String ref, final String subject, final long number, final String sha) throws Exception {
        return mvc.perform(get("/api/projects/{ref}/openspec/pull-requests", ref).with(token.apply(subject, false))
                .param("pullRequest", Long.toString(number)).param("sourceRepository", "1234").param("headSha", sha));
    }
}
