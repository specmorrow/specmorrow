package com.specmorrow.review;

import java.util.Arrays;

import com.specmorrow.account.AccountITestFixture;
import tools.jackson.databind.json.JsonMapper;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

public final class MentionITestFixture {
    private MentionITestFixture() { }

    /** Answers Keycloak lookups of {@code subject} as an account with {@code username}. */
    public static void stubPerson(final String subject, final String username, final boolean enabled) throws Exception {
        stubPerson(subject, username, "Name", username, enabled);
    }

    public static void stubPerson(final String subject, final String username, final String firstName, final String lastName, final boolean enabled) throws Exception {
        AccountITestFixture.stubAdminToken();
        stubFor(get(urlPathEqualTo("/admin/realms/specmorrow/users/" + subject)).willReturn(okJson(new JsonMapper()
                .writeValueAsString(AccountITestFixture.keycloakUser(subject, username, username + "@example.test", firstName, lastName, enabled)))));
    }

    /** One mention reference; {@code start} is the offset of the @. */
    public static String mention(final String subject, final int start, final int end) {
        return "{\"subject\":\"" + subject + "\",\"start\":" + start + ",\"end\":" + end + "}";
    }

    /** {@code body}, a JSON object, with a {@code mentions} array added. */
    public static String withMentions(final String body, final String... mentions) {
        return body.substring(0, body.length() - 1) + ",\"mentions\":[" + String.join(",", Arrays.asList(mentions)) + "]}";
    }
}
