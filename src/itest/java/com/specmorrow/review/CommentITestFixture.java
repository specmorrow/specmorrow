package com.specmorrow.review;

import com.jayway.jsonpath.JsonPath;
import org.springframework.test.web.servlet.ResultActions;

public final class CommentITestFixture {
    public static final String CHANGE = "changes/demo";
    public static final String QUOTE = "The system SHALL work.";
    public static final String SUGGESTION = "The system SHALL work offline.";

    private CommentITestFixture() { }

    /** A change request on {@code requirement}, with optional quote and suggestion. */
    public static String changeRequest(final String requirement, final String quote, final String suggestion) {
        final String base = ReviewITestFixture.decision(requirement, "CHANGES_REQUESTED");
        return base.substring(0, base.length() - 1) + (quote == null ? "" : ",\"quote\":\"" + quote + "\"")
                + (suggestion == null ? "" : ",\"suggestion\":\"" + suggestion + "\"") + "}";
    }

    /** {@code body}, a decision JSON object, naming {@code requester} as the change request's requester (SP-C-0016). */
    public static String withRequester(final String body, final String requester) {
        return body.substring(0, body.length() - 1) + ",\"requester\":\"" + requester + "\"}";
    }

    public static String discussion(final String requirement, final String body) {
        return "{\"path\":\"" + ReviewITestFixture.PATH + "\",\"requirement\":\"" + requirement + "\",\"body\":\"" + body + "\"}";
    }

    public static String reply(final String body) {
        return "{\"body\":\"" + body + "\"}";
    }

    public static String status(final String status) {
        return "{\"status\":\"" + status + "\"}";
    }

    public static String status(final String status, final String note) {
        return "{\"status\":\"" + status + "\",\"note\":\"" + note + "\"}";
    }

    /** The reference of the first thread in a list response. */
    public static String firstRef(final ResultActions list) throws Exception {
        return JsonPath.read(list.andReturn().getResponse().getContentAsString(), "$[0].ref");
    }
}
