package com.specmorrow.account;

import java.util.List;
import java.util.Map;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.account.service.AccountMutationService;
import com.specmorrow.dto.UpdateOwnProfileRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.ResultActions;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.stubbing.Scenario.STARTED;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("UpdateMyAccount")
class UpdateMyAccountTest extends BaseIntegrationTest {
    @Autowired
    private AccountMutationService mutations;

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("updateMyAccount")
    class UpdateMyAccount {
        @Test
        @DisplayName("Should update the authenticated user's own profile")
        void updatesOwnProfile() throws Exception {
            // Arrange
            final String subject = subject();
            final String userPath = "/admin/realms/specmorrow/users/" + subject;
            final Map<String, Object> existing =
                    AccountITestFixture.keycloakUser(
                            subject, "reviewer", "reviewer@example.test", "Review", "User", true);
            final Map<String, Object> updated =
                    AccountITestFixture.keycloakUser(
                            subject,
                            "reviewer",
                            "updated@example.test",
                            "Updated",
                            "Profile",
                            true);
            AccountITestFixture.stubAdminToken();
            stubFor(
                    get(urlEqualTo(userPath))
                            .inScenario("profile-update")
                            .whenScenarioStateIs(STARTED)
                            .willReturn(okJson(jsonMapper.writeValueAsString(existing))));
            stubFor(
                    put(urlEqualTo(userPath))
                            .inScenario("profile-update")
                            .whenScenarioStateIs(STARTED)
                            .willSetStateTo("updated")
                            .willReturn(aResponse().withStatus(204)));
            stubFor(
                    get(urlEqualTo(userPath))
                            .inScenario("profile-update")
                            .whenScenarioStateIs("updated")
                            .willReturn(okJson(jsonMapper.writeValueAsString(updated))));
            stubFor(
                    get(urlEqualTo(userPath + "/role-mappings/realm"))
                            .willReturn(
                                    okJson(
                                            jsonMapper.writeValueAsString(
                                                    List.of(AccountITestFixture.role("USER"))))));

            // Act
            final ResultActions response =
                    accounts()
                            .updateMyAccount(
                                    AccountITestFixture.updateOwnProfileRequest(), subject);

            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$.accountId").value(subject))
                    .andExpect(jsonPath("$.email").value("updated@example.test"))
                    .andExpect(jsonPath("$.firstName").value("Updated"))
                    .andExpect(jsonPath("$.lastName").value("Profile"));
        }

        @Test
        @DisplayName(
                "Should prevent updating another user's profile through the application service")
        void preventsUpdatingAnotherProfile() {
            // Arrange
            authenticateAs("current-user");
            final UpdateOwnProfileRequest request = AccountITestFixture.updateOwnProfileRequest();

            // Act / Assert
            assertThrows(
                    AccessDeniedException.class,
                    () -> mutations.updateOwnProfile("other-user", request));
        }
    }

    private void authenticateAs(final String subject) {
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(subject, "", List.of()));
    }
}
