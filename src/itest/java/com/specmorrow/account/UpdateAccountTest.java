package com.specmorrow.account;

import java.util.List;
import java.util.Map;

import com.specmorrow.BaseIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.delete;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static com.github.tomakehurst.wiremock.stubbing.Scenario.STARTED;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("UpdateAccount")
class UpdateAccountTest extends BaseIntegrationTest {
    @Nested
    @DisplayName("updateAccount")
    class UpdateAccount {
        @Test
        @DisplayName("Should reject an administrator disabling their own account")
        void rejectsAdministratorDisablingOwnAccount() throws Exception {
            // Arrange
            final String currentAccount = subject();

            // Act
            final ResultActions response =
                    accounts()
                            .updateAccount(
                                    AccountITestFixture.updateAccountRequest(currentAccount, false),
                                    currentAccount,
                                    true);

            // Assert
            response.andExpect(status().isConflict());
        }

        @Test
        @DisplayName("Should forbid a non-administrator from updating an account")
        void forbidsNonAdministratorUpdate() throws Exception {
            // Arrange
            final String currentAccount = subject();

            // Act
            final ResultActions response =
                    accounts()
                            .updateAccount(
                                    AccountITestFixture.updateAccountRequest("target-user", true),
                                    currentAccount,
                                    false);

            // Assert
            response.andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Should update another account successfully")
        void updatesAnotherAccount() throws Exception {
            // Act
            final Map<String, Object> target =
                    AccountITestFixture.keycloakUser(
                            "target-user", "target", "target@example.test", "Target", "User", true);
            final String userPath = "/admin/realms/specmorrow/users/target-user";
            final Map<String, Object> updated =
                    AccountITestFixture.keycloakUser(
                            "target-user", "target", "admin@example.test", "Admin", "User", false);
            AccountITestFixture.stubAdminToken();
            stubFor(
                    get(urlEqualTo(userPath))
                            .inScenario("account-update")
                            .whenScenarioStateIs(STARTED)
                            .willReturn(okJson(jsonMapper.writeValueAsString(target))));
            stubFor(
                    put(urlEqualTo(userPath))
                            .inScenario("account-update")
                            .whenScenarioStateIs(STARTED)
                            .willSetStateTo("updated")
                            .willReturn(aResponse().withStatus(204)));
            stubFor(
                    get(urlEqualTo(userPath))
                            .inScenario("account-update")
                            .whenScenarioStateIs("updated")
                            .willReturn(okJson(jsonMapper.writeValueAsString(updated))));
            stubFor(
                    get(urlEqualTo(userPath + "/role-mappings/realm"))
                            .willReturn(
                                    okJson(
                                            jsonMapper.writeValueAsString(
                                                    List.of(AccountITestFixture.role("USER"))))));
            stubFor(
                    delete(urlEqualTo(userPath + "/role-mappings/realm"))
                            .willReturn(aResponse().withStatus(204)));
            stubFor(
                    get(urlPathMatching("/admin/realms/specmorrow/roles/.*"))
                            .willReturn(
                                    okJson(
                                            jsonMapper.writeValueAsString(
                                                    AccountITestFixture.role("USER")))));
            stubFor(
                    post(urlEqualTo(userPath + "/role-mappings/realm"))
                            .willReturn(aResponse().withStatus(204)));
            final ResultActions response =
                    accounts()
                            .updateAccount(
                                    AccountITestFixture.updateAccountRequest("target-user", false),
                                    subject(),
                                    true);

            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$.accountId").value("target-user"))
                    .andExpect(jsonPath("$.enabled").value(false));
        }
    }
}
