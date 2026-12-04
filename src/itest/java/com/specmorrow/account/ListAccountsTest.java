package com.specmorrow.account;

import java.util.List;
import java.util.Map;

import com.specmorrow.BaseIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("ListAccounts")
class ListAccountsTest extends BaseIntegrationTest {
    @Nested
    @DisplayName("listAccounts")
    class ListAccounts {
        @Test
        @DisplayName("Should return managed accounts to an administrator")
        void returnsAccountsToAdministrator() throws Exception {
            // Arrange
            final Map<String, Object> account =
                    AccountITestFixture.keycloakUser(
                            "account-1",
                            "reviewer",
                            "reviewer@example.test",
                            "Review",
                            "User",
                            true);
            AccountITestFixture.stubAdminToken();
            stubFor(
                    get(urlPathEqualTo("/admin/realms/specmorrow/users"))
                            .withQueryParam("max", equalTo("1000"))
                            .willReturn(okJson(jsonMapper.writeValueAsString(List.of(account)))));
            stubFor(
                    get(urlEqualTo("/admin/realms/specmorrow/users/account-1/role-mappings/realm"))
                            .willReturn(
                                    okJson(
                                            jsonMapper.writeValueAsString(
                                                    List.of(
                                                            AccountITestFixture.role("USER"),
                                                            AccountITestFixture.role(
                                                                    "REVIEWER"))))));

            // Act
            final ResultActions response = accounts().listAccounts(subject(), true);

            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].accountId").value("account-1"))
                    .andExpect(jsonPath("$[0].username").value("reviewer"))
                    .andExpect(jsonPath("$[0].roles").isArray());
        }

        @Test
        @DisplayName("Should get the admin token from the app realm with the admin client")
        void requestsTokenWithAdminClientInAppRealm() throws Exception {
            // Arrange
            AccountITestFixture.stubAdminToken();
            stubFor(
                    get(urlPathEqualTo("/admin/realms/specmorrow/users"))
                            .withQueryParam("max", equalTo("1000"))
                            .willReturn(okJson("[]")));

            // Act
            final ResultActions response = accounts().listAccounts(subject(), true);

            // Assert
            response.andExpect(status().isOk());
            verify(
                    postRequestedFor(urlPathEqualTo(AccountITestFixture.ADMIN_TOKEN_PATH))
                            .withFormParam("grant_type", equalTo("client_credentials"))
                            .withFormParam("client_id", equalTo("specmorrow-admin"))
                            .withFormParam("client_secret", equalTo("itest-admin-secret")));
            verify(0, postRequestedFor(urlPathMatching("/realms/master/.*")));
        }

        @Test
        @DisplayName("Should forbid listing accounts to a non-administrator")
        void forbidsNonAdministrator() throws Exception {
            // Act
            final ResultActions response = accounts().listAccounts(subject(), false);

            // Assert
            response.andExpect(status().isForbidden());
        }
    }
}
