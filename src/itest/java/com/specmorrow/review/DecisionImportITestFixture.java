package com.specmorrow.review;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import com.specmorrow.account.AccountITestFixture;
import com.specmorrow.openspec.GitHubITestFixture;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.notFound;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

/** Requirements with stable IDs and external review records for the decision-import tests (SP-RV-0017 to SP-RV-0023). */
public final class DecisionImportITestFixture {
    public static final String SOURCE = "review-artifact";
    public static final String FIRST_BODY = "The system SHALL work.\n#### Scenario: Works";
    public static final String DELTA = "## ADDED Requirements\n### Requirement: `SA-T-0001` First\n" + FIRST_BODY
            + "\n### Requirement: `SA-T-0002` Second\nThe system SHALL also work.\n";
    public static final String FIRST = "`SA-T-0001` First";
    public static final String CHANGE = "changes/demo";
    public static final String FIRST_HASH = hash(FIRST_BODY);
    public static final String SECOND_HASH = hash("The system SHALL also work.");

    private DecisionImportITestFixture() { }

    /** Recreates the repository with requirement IDs in the demo change; returns its SHA. */
    public static String stubRepository() {
        return GitHubITestFixture.stubRepository(Map.of("openspec/specs/project/spec.md", "### Requirement: `SA-T-0009` Baseline\n\nThe system SHALL exist.\n",
                "openspec/" + ReviewITestFixture.PATH, DELTA));
    }

    /** Answers Keycloak account lookups for {@code id}; any other account is unknown. */
    public static void stubAccount(final String id, final String firstName, final String lastName) throws Exception {
        AccountITestFixture.stubAdminToken();
        stubFor(get(urlPathEqualTo("/admin/realms/specmorrow/users/" + id)).willReturn(okJson(new tools.jackson.databind.json.JsonMapper()
                .writeValueAsString(AccountITestFixture.keycloakUser(id, firstName.toLowerCase(), firstName + "@example.test", firstName, lastName, true)))));
    }

    public static void stubUnknownAccount(final String id) {
        AccountITestFixture.stubAdminToken();
        stubFor(get(urlPathEqualTo("/admin/realms/specmorrow/users/" + id)).willReturn(notFound()));
    }

    public static String record(final String id, final String status, final String reviewer, final String at, final String note, final String hash) {
        return "{\"requirementId\":\"" + id + "\"" + (status == null ? "" : ",\"status\":\"" + status + "\"")
                + (reviewer == null ? "" : ",\"reviewedBy\":\"" + reviewer + "\"") + ",\"reviewedAt\":\"" + at + "\""
                + (note == null ? "" : ",\"note\":\"" + note + "\"") + (hash == null ? "" : ",\"contentHash\":\"" + hash + "\"") + "}";
    }

    /** {@code record} with a trailing {@code "response"} or {@code "resolution"} object appended. */
    public static String withFollowUp(final String record, final String field, final String json) {
        return record.substring(0, record.length() - 1) + ",\"" + field + "\":" + json + "}";
    }

    public static String request(final List<String> records, final Map<String, String> reviewers, final List<String> includeUnverified) {
        final StringBuilder body = new StringBuilder("{\"source\":\"" + SOURCE + "\",\"records\":[" + String.join(",", records) + "]");
        if (!reviewers.isEmpty()) {
            body.append(",\"reviewers\":[").append(String.join(",", reviewers.entrySet().stream()
                    .map(entry -> "{\"name\":\"" + entry.getKey() + "\",\"accountId\":\"" + entry.getValue() + "\"}").toList())).append(']');
        }
        if (!includeUnverified.isEmpty()) {
            body.append(",\"includeUnverified\":[\"").append(String.join("\",\"", includeUnverified)).append("\"]");
        }
        return body.append('}').toString();
    }

    /** {@code request} with the carry-forward switch on (SP-RV-0032). */
    public static String carryForward(final String request) {
        return request.substring(0, request.length() - 1) + ",\"carryForward\":true}";
    }

    public static String hash(final String body) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body.strip().getBytes(StandardCharsets.UTF_8))).substring(0, 12);
        } catch (final java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
