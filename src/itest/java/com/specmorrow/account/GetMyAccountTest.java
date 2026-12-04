package com.specmorrow.account;

import java.util.List;

import com.specmorrow.BaseIntegrationTest;
import com.specmorrow.account.service.AccountQueryService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.ResultActions;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("GetMyAccount")
class GetMyAccountTest extends BaseIntegrationTest {
    @Autowired
    private AccountQueryService queries;

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("getMyAccount")
    class GetMyAccount {
        @Test
        @DisplayName("Should return the authenticated user's account")
        void returnsOwnAccount() throws Exception {
            // Arrange
            final String subject = subject();
            AccountITestFixture.stubAdminToken();
            stubFor(
                    get(urlEqualTo("/admin/realms/specmorrow/users/" + subject))
                            .willReturn(
                                    okJson(
                                            jsonMapper.writeValueAsString(
                                                    AccountITestFixture.keycloakUser(
                                                            subject,
                                                            "reviewer",
                                                            "reviewer@example.test",
                                                            "Review",
                                                            "User",
                                                            true)))));
            stubFor(
                    get(urlEqualTo(
                                    "/admin/realms/specmorrow/users/"
                                            + subject
                                            + "/role-mappings/realm"))
                            .willReturn(
                                    okJson(
                                            jsonMapper.writeValueAsString(
                                                    List.of(AccountITestFixture.role("USER"))))));

            // Act
            final ResultActions response = accounts().getMyAccount(subject);

            // Assert
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$.accountId").value(subject))
                    .andExpect(jsonPath("$.username").value("reviewer"))
                    .andExpect(jsonPath("$.password").doesNotExist());
        }

        @Test
        @DisplayName("Should require authentication")
        void requiresAuthentication() throws Exception {
            // Act
            final ResultActions response = accounts().getMyAccountWithoutAuthentication();

            // Assert
            response.andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("getAccount")
    class GetAccount {
        @Test
        @DisplayName(
                "Should prevent reading another user's account through the application service")
        void preventsReadingAnotherAccount() {
            // Arrange
            authenticateAs("current-user");

            // Act / Assert
            assertThrows(AccessDeniedException.class, () -> queries.get("other-user"));
        }
    }

    private void authenticateAs(final String subject) {
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(subject, "", List.of()));
    }
}
