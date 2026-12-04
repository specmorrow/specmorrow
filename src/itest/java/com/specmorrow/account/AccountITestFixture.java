package com.specmorrow.account;

import java.util.Map;
import java.util.Set;

import com.specmorrow.dto.CreateAccountRequest;
import com.specmorrow.dto.UpdateAccountRequest;
import com.specmorrow.dto.UpdateOwnProfileRequest;

import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

public final class AccountITestFixture {
    public static final String ADMIN_TOKEN_PATH = "/realms/specmorrow/protocol/openid-connect/token";

    private AccountITestFixture() { }

    /** Answers the admin client's token request in the configured realm. */
    public static void stubAdminToken() {
        stubFor(post(urlPathEqualTo(ADMIN_TOKEN_PATH)).willReturn(okJson("{\"access_token\":\"test\"}")));
    }

    public static UpdateAccountRequest updateAccountRequest(
            final String accountId, final boolean enabled) {
        return UpdateAccountRequest.builder()
                .accountId(accountId)
                .email("admin@example.test")
                .firstName("Admin")
                .lastName("User")
                .roles(Set.of(UpdateAccountRequest.RolesEnum.ADMIN))
                .enabled(enabled)
                .build();
    }

    public static CreateAccountRequest createAccountRequest() {
        return CreateAccountRequest.builder()
                .username("reviewer")
                .email("reviewer@example.test")
                .firstName("Review")
                .lastName("User")
                .password("StrongPassword1!")
                .roles(Set.of(CreateAccountRequest.RolesEnum.REVIEWER))
                .build();
    }

    public static UpdateOwnProfileRequest updateOwnProfileRequest() {
        return UpdateOwnProfileRequest.builder()
                .email("updated@example.test")
                .firstName("Updated")
                .lastName("Profile")
                .build();
    }

    public static Map<String, Object> keycloakUser(
            final String id,
            final String username,
            final String email,
            final String firstName,
            final String lastName,
            final boolean enabled) {
        return new java.util.HashMap<>(
                Map.of(
                        "id",
                        id,
                        "username",
                        username,
                        "email",
                        email,
                        "firstName",
                        firstName,
                        "lastName",
                        lastName,
                        "enabled",
                        enabled));
    }

    public static Map<String, Object> role(final String name) {
        return Map.of("id", name.toLowerCase(), "name", name);
    }
}
