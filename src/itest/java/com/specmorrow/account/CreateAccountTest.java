package com.specmorrow.account;

import java.util.List;
import java.util.Map;

import com.specmorrow.BaseIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.client.HttpClientErrorException;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("CreateAccount")
class CreateAccountTest extends BaseIntegrationTest {
    @Nested
    @DisplayName("createAccount")
    class CreateAccount {
        @Test
        @DisplayName("Should create an account and return it without credentials")
        void createsAccount() throws Exception {
            // Arrange
            final Map<String, Object> account =
                    AccountITestFixture.keycloakUser(
                            "created-account",
                            "reviewer",
                            "reviewer@example.test",
                            "Review",
                            "User",
                            true);
            AccountITestFixture.stubAdminToken();
            stubFor(get(urlPathEqualTo("/admin/realms/specmorrow/users")).willReturn(okJson("[]")));
            stubFor(
                    post(urlPathEqualTo("/admin/realms/specmorrow/users"))
                            .willReturn(
                                    aResponse()
                                            .withStatus(201)
                                            .withHeader(
                                                    "Location",
                                                    "http://localhost/admin/realms/specmorrow/users/created-account")));
            stubFor(
                    put(urlEqualTo("/admin/realms/specmorrow/users/created-account/reset-password"))
                            .willReturn(aResponse().withStatus(204)));
            stubFor(
                    get(urlPathMatching("/admin/realms/specmorrow/roles/.*"))
                            .willReturn(
                                    okJson(
                                            jsonMapper.writeValueAsString(
                                                    AccountITestFixture.role("USER")))));
            stubFor(
                    post(urlEqualTo(
                                    "/admin/realms/specmorrow/users/created-account/role-mappings/realm"))
                            .willReturn(aResponse().withStatus(204)));
            stubFor(
                    put(urlEqualTo("/admin/realms/specmorrow/users/created-account"))
                            .willReturn(aResponse().withStatus(204)));
            stubFor(
                    get(urlEqualTo("/admin/realms/specmorrow/users/created-account"))
                            .willReturn(okJson(jsonMapper.writeValueAsString(account))));
            stubFor(
                    get(urlEqualTo(
                                    "/admin/realms/specmorrow/users/created-account/role-mappings/realm"))
                            .willReturn(
                                    okJson(
                                            jsonMapper.writeValueAsString(
                                                    List.of(
                                                            AccountITestFixture.role("USER"),
                                                            AccountITestFixture.role(
                                                                    "REVIEWER"))))));

            // Act
            final ResultActions response =
                    accounts()
                            .createAccount(
                                    AccountITestFixture.createAccountRequest(), subject(), true);

            // Assert
            response.andExpect(status().isCreated())
                    .andExpect(jsonPath("$.accountId").value("created-account"))
                    .andExpect(jsonPath("$.roles").isArray())
                    .andExpect(jsonPath("$.password").doesNotExist());
        }

        @Test
        @DisplayName("Should fail without changing Keycloak when the admin client is rejected")
        void failsWhenAdminClientRejected() throws Exception {
            // Arrange
            stubFor(
                    post(urlPathEqualTo(AccountITestFixture.ADMIN_TOKEN_PATH))
                            .willReturn(aResponse().withStatus(401)));

            // Act
            final Throwable failure =
                    catchThrowable(
                            () ->
                                    accounts()
                                            .createAccount(
                                                    AccountITestFixture.createAccountRequest(),
                                                    subject(),
                                                    true));

            // Assert
            assertThat(failure).rootCause().isInstanceOf(HttpClientErrorException.Unauthorized.class);
            verify(0, postRequestedFor(urlPathMatching("/admin/.*")));
            verify(0, putRequestedFor(urlPathMatching("/admin/.*")));
        }

        @Test
        @DisplayName("Should forbid account creation to a non-administrator")
        void forbidsNonAdministrator() throws Exception {
            // Act
            final ResultActions response =
                    accounts()
                            .createAccount(
                                    AccountITestFixture.createAccountRequest(), subject(), false);

            // Assert
            response.andExpect(status().isForbidden());
        }
    }
}
