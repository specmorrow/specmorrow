package com.specmorrow;

import java.util.function.BiFunction;

import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

public final class ReviewApiTestClient {
    private final MockMvc mvc;
    private final BiFunction<String, Boolean, JwtRequestPostProcessor> token;

    public ReviewApiTestClient(final MockMvc mvc,
            final BiFunction<String, Boolean, JwtRequestPostProcessor> token) {
        this.mvc = mvc;
        this.token = token;
    }

    public ResultActions listChangeReviews(final String ref, final String sha, final String subject) throws Exception {
        return listChangeReviews(ref, sha, subject, false);
    }

    public ResultActions listChangeReviews(final String ref, final String sha, final String subject,
            final boolean administrator) throws Exception {
        final MockHttpServletRequestBuilder request = get("/api/projects/{ref}/openspec/snapshots/{sha}/reviews", ref, sha);
        if (subject != null) {
            request.with(token.apply(subject, administrator));
        }
        return mvc.perform(request);
    }

    public ResultActions listChangeRequesters(final String ref, final String subject, final boolean administrator) throws Exception {
        final MockHttpServletRequestBuilder request = get("/api/projects/{ref}/change-requesters", ref);
        if (subject != null) {
            request.with(token.apply(subject, administrator));
        }
        return mvc.perform(request);
    }

    /** {@code requester} null clears it. */
    public ResultActions setChangeRequester(final String ref, final String subject, final boolean administrator, final String change,
            final String requester, final String key) throws Exception {
        final MockHttpServletRequestBuilder request = put("/api/projects/{ref}/change-requesters", ref).contentType(APPLICATION_JSON)
                .content("{\"change\":\"" + change + "\"" + (requester == null ? "" : ",\"requester\":\"" + requester + "\"") + "}");
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        if (subject != null) {
            request.with(token.apply(subject, administrator));
        }
        return mvc.perform(request);
    }

    public ResultActions listMyReviewMentions(final String subject, final boolean administrator, final Integer page, final Integer size)
            throws Exception {
        final MockHttpServletRequestBuilder request = get("/api/review-mentions");
        if (page != null) {
            request.param("page", page.toString());
        }
        if (size != null) {
            request.param("size", size.toString());
        }
        if (subject != null) {
            request.with(token.apply(subject, administrator));
        }
        return mvc.perform(request);
    }

    public ResultActions recordRequirementDecision(final String ref, final String sha, final String subject,
            final String body) throws Exception {
        return recordRequirementDecision(ref, sha, subject, body, null);
    }

    public ResultActions recordRequirementDecision(final String ref, final String sha, final String subject,
            final String body, final String key) throws Exception {
        final MockHttpServletRequestBuilder request = post("/api/projects/{ref}/openspec/snapshots/{sha}/decisions", ref, sha)
                .contentType(APPLICATION_JSON).content(body);
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        if (subject != null) {
            request.with(token.apply(subject, false));
        }
        return mvc.perform(request);
    }
    public ResultActions recordRequirementDecisionAs(final String ref, final String sha, final JwtRequestPostProcessor caller,
            final String body) throws Exception {
        return mvc.perform(post("/api/projects/{ref}/openspec/snapshots/{sha}/decisions", ref, sha)
                .contentType(APPLICATION_JSON).content(body).with(caller));
    }

    public ResultActions listChangeDecisionHistory(final String ref, final String sha, final String subject,
            final String changePath) throws Exception {
        return listChangeDecisionHistory(ref, sha, subject, changePath, false);
    }

    public ResultActions listChangeDecisionHistory(final String ref, final String sha, final String subject,
            final String changePath, final boolean administrator) throws Exception {
        final MockHttpServletRequestBuilder request = get("/api/projects/{ref}/openspec/snapshots/{sha}/decisions", ref, sha);
        if (changePath != null) {
            request.param("changePath", changePath);
        }
        if (subject != null) {
            request.with(token.apply(subject, administrator));
        }
        return mvc.perform(request);
    }

    public ResultActions listRequirementVersions(final String ref, final String sha, final String subject,
            final String path, final String requirement) throws Exception {
        final MockHttpServletRequestBuilder request = get("/api/projects/{ref}/openspec/snapshots/{sha}/requirement-versions", ref, sha)
                .param("path", path).param("requirement", requirement);
        if (subject != null) {
            request.with(token.apply(subject, false));
        }
        return mvc.perform(request);
    }

    public ResultActions listPullRequestRequirementVersions(final String ref, final String sha, final String subject,
            final long number, final String path, final String requirement) throws Exception {
        return mvc.perform(get("/api/projects/{ref}/openspec/snapshots/{sha}/requirement-versions", ref, sha).param("path", path).param("requirement", requirement)
                .param("pullRequest", Long.toString(number)).param("sourceRepository", "1234").with(token.apply(subject, false)));
    }

    public ResultActions listPullRequestDecisionHistory(final String ref, final String sha, final String subject,
            final long number, final String changePath) throws Exception {
        return mvc.perform(get("/api/projects/{ref}/openspec/snapshots/{sha}/decisions", ref, sha).param("changePath", changePath)
                .param("pullRequest", Long.toString(number)).param("sourceRepository", "1234").with(token.apply(subject, false)));
    }

    public ResultActions listPullRequestReviews(final String ref, final String sha, final String subject, final long number) throws Exception {
        return mvc.perform(get("/api/projects/{ref}/openspec/snapshots/{sha}/reviews", ref, sha)
                .param("pullRequest", Long.toString(number)).param("sourceRepository", "1234").with(token.apply(subject, false)));
    }

    public ResultActions getPullRequestApproval(final String ref, final String sha, final String subject, final long number) throws Exception {
        return mvc.perform(get("/api/projects/{ref}/openspec/snapshots/{sha}/pull-request-approval", ref, sha)
                .param("pullRequest", Long.toString(number)).param("sourceRepository", "1234").with(token.apply(subject, false)));
    }

    public ResultActions recordPullRequestDecision(final String ref, final String sha, final String subject,
            final long number, final String body) throws Exception {
        return mvc.perform(post("/api/projects/{ref}/openspec/snapshots/{sha}/decisions", ref, sha)
                .param("pullRequest", Long.toString(number)).param("sourceRepository", "1234").contentType(APPLICATION_JSON).content(body).with(token.apply(subject, false)));
    }

    /** Previews an import as {@code subject}; {@code administrator} adds the ADMIN role, a null subject sends no token. */
    public ResultActions previewDecisionImport(final String ref, final String sha, final String subject, final boolean administrator,
            final String body) throws Exception {
        final MockHttpServletRequestBuilder request = post("/api/projects/{ref}/openspec/snapshots/{sha}/decision-imports/preview", ref, sha)
                .contentType(APPLICATION_JSON).content(body);
        if (subject != null) {
            request.with(token.apply(subject, administrator));
        }
        return mvc.perform(request);
    }

    public ResultActions importDecisions(final String ref, final String sha, final String subject, final boolean administrator,
            final String body, final String key) throws Exception {
        final MockHttpServletRequestBuilder request = post("/api/projects/{ref}/openspec/snapshots/{sha}/decision-imports", ref, sha)
                .contentType(APPLICATION_JSON).content(body);
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        if (subject != null) {
            request.with(token.apply(subject, administrator));
        }
        return mvc.perform(request);
    }

    public ResultActions listBaselineReviews(final String ref, final String sha, final String subject) throws Exception {
        final MockHttpServletRequestBuilder request = get("/api/projects/{ref}/openspec/snapshots/{sha}/baseline-reviews", ref, sha);
        if (subject != null) {
            request.with(token.apply(subject, false));
        }
        return mvc.perform(request);
    }
}
