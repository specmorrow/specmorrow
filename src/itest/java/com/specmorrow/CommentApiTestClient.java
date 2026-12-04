package com.specmorrow;

import java.util.function.BiFunction;

import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Change-request thread operations; a non-null {@code pullRequest} addresses that PR source. */
public final class CommentApiTestClient {
    private static final String THREADS = "/api/projects/{ref}/openspec/snapshots/{sha}/change-requests";
    private final MockMvc mvc;
    private final BiFunction<String, Boolean, JwtRequestPostProcessor> token;

    public CommentApiTestClient(final MockMvc mvc, final BiFunction<String, Boolean, JwtRequestPostProcessor> token) {
        this.mvc = mvc;
        this.token = token;
    }

    public ResultActions listChangeRequestThreads(final String ref, final String sha, final String subject, final String changePath) throws Exception {
        return listChangeRequestThreads(ref, sha, subject, changePath, null);
    }

    public ResultActions listChangeRequestThreads(final String ref, final String sha, final String subject, final String changePath,
            final Long pullRequest) throws Exception {
        final MockHttpServletRequestBuilder request = get(THREADS, ref, sha);
        if (changePath != null) {
            request.param("changePath", changePath);
        }
        return mvc.perform(scoped(request, subject, pullRequest));
    }

    public ResultActions startDiscussionThread(final String ref, final String sha, final String subject, final String body,
            final String key, final Long pullRequest) throws Exception {
        return mvc.perform(scoped(post("/api/projects/{ref}/openspec/snapshots/{sha}/discussions", ref, sha).contentType(APPLICATION_JSON).content(body), subject, pullRequest, key));
    }

    public ResultActions replyToChangeRequestThread(final String ref, final String sha, final String subject, final String thread,
            final String body, final String key, final Long pullRequest) throws Exception {
        return mvc.perform(scoped(post(THREADS + "/{thread}/replies", ref, sha, thread).contentType(APPLICATION_JSON).content(body), subject, pullRequest, key));
    }

    public ResultActions updateChangeRequestThreadStatus(final String ref, final String sha, final String subject, final String thread,
            final String body, final String key, final Long pullRequest) throws Exception {
        return mvc.perform(scoped(post(THREADS + "/{thread}/status", ref, sha, thread).contentType(APPLICATION_JSON).content(body), subject, pullRequest, key));
    }

    public ResultActions updateChangeRequestThreadStatusAs(final String ref, final String sha, final JwtRequestPostProcessor caller,
            final String thread, final String body) throws Exception {
        return mvc.perform(post(THREADS + "/{thread}/status", ref, sha, thread).contentType(APPLICATION_JSON).content(body).with(caller));
    }

    public ResultActions searchProjectMentionRecipients(final String ref, final String subject, final boolean administrator, final String prefix)
            throws Exception {
        final MockHttpServletRequestBuilder request = post("/api/projects/{ref}/mention-recipients/search", ref).contentType(APPLICATION_JSON)
                .content(prefix == null ? "{}" : "{\"prefix\":\"" + prefix + "\"}");
        if (subject != null) {
            request.with(token.apply(subject, administrator));
        }
        return mvc.perform(request);
    }

    private MockHttpServletRequestBuilder scoped(final MockHttpServletRequestBuilder request, final String subject, final Long pullRequest) {
        return scoped(request, subject, pullRequest, null);
    }

    private MockHttpServletRequestBuilder scoped(final MockHttpServletRequestBuilder request, final String subject, final Long pullRequest,
            final String key) {
        if (pullRequest != null) {
            request.param("pullRequest", Long.toString(pullRequest)).param("sourceRepository", "1234");
        }
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        if (subject != null) {
            request.with(token.apply(subject, false));
        }
        return request;
    }
}
