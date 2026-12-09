package com.specmorrow.account.infrastructure;

import java.util.List;
import java.util.Map;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.specmorrow.account.configuration.KeycloakAdminProperties;
import com.specmorrow.account.exception.AccountNotFoundException;
import com.specmorrow.account.exception.DuplicateAccountUsernameException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@DisplayName("KeycloakAdminClient")
class KeycloakAdminClientTest {
    private static final String BASE = "http://keycloak";
    private static final String TOKEN_URL = BASE + "/realms/specmorrow/protocol/openid-connect/token";
    private static final String USER_URL = BASE + "/admin/realms/specmorrow/users/u1";
    private static final String USERS_URL = BASE + "/admin/realms/specmorrow/users";

    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private final Logger logger = (Logger) LoggerFactory.getLogger(KeycloakAdminClient.class);
    private MockRestServiceServer server;
    private KeycloakAdminClient keycloak;

    @BeforeEach
    void setUp() {
        logs.start();
        logger.addAppender(logs);
        final RestClient.Builder builder = RestClient.builder().baseUrl(BASE);
        server = MockRestServiceServer.bindTo(builder).build();
        keycloak = new KeycloakAdminClient(
                new KeycloakAdminProperties(BASE, "specmorrow", "specmorrow-admin", "secret"), builder.build());
    }

    @AfterEach
    void detachLogs() {
        logger.detachAppender(logs);
    }

    private void expectToken() {
        server.expect(requestTo(TOKEN_URL)).andExpect(method(POST))
                .andRespond(withSuccess("{\"access_token\":\"tok\"}", MediaType.APPLICATION_JSON));
    }

    @Nested
    @DisplayName("user")
    class User {
        @Test
        @DisplayName("Should return the user with a bearer token when Keycloak finds it")
        void returnsUser() {
            // Arrange
            expectToken();
            server.expect(requestTo(USER_URL)).andExpect(method(GET))
                    .andExpect(header("Authorization", "Bearer tok"))
                    .andRespond(withSuccess("{\"username\":\"ada\"}", MediaType.APPLICATION_JSON));
            // Act
            final Map<String, Object> user = keycloak.user("u1");
            // Assert
            assertThat(user).containsEntry("username", "ada");
            server.verify();
        }

        @Test
        @DisplayName("Should throw AccountNotFoundException when Keycloak answers 404")
        void mapsNotFound() {
            // Arrange
            expectToken();
            server.expect(requestTo(USER_URL)).andRespond(withStatus(HttpStatus.NOT_FOUND));
            // Act / Assert
            assertThatThrownBy(() -> keycloak.user("u1")).isInstanceOf(AccountNotFoundException.class);
        }

        @Test
        @DisplayName("Should propagate the server error when Keycloak answers 500")
        void propagatesServerError() {
            // Arrange
            expectToken();
            server.expect(requestTo(USER_URL)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
            // Act / Assert
            assertThatThrownBy(() -> keycloak.user("u1")).isInstanceOf(HttpServerErrorException.class);
        }
    }

    @Nested
    @DisplayName("users")
    class Users {
        @Test
        @DisplayName("Should propagate a RestClientException when the token request is rejected")
        void failsWhenTokenRejected() {
            // Arrange
            server.expect(requestTo(TOKEN_URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));
            // Act / Assert
            assertThatThrownBy(() -> keycloak.users()).isInstanceOf(RestClientException.class);
        }

        @Test
        @DisplayName("Should fail when the token response has no access_token")
        void failsWithoutAccessToken() {
            // Arrange
            server.expect(requestTo(TOKEN_URL))
                    .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
            // Act / Assert
            assertThatThrownBy(() -> keycloak.users())
                    .isInstanceOf(RestClientException.class)
                    .hasMessageContaining("no access token");
        }

        @Test
        @DisplayName("Should return the users when Keycloak answers 200")
        void returnsUsers() {
            // Arrange
            expectToken();
            server.expect(requestTo(USERS_URL + "?max=1000"))
                    .andRespond(withSuccess("[{\"username\":\"ada\"}]", MediaType.APPLICATION_JSON));
            // Act
            final List<Map<String, Object>> users = keycloak.users();
            // Assert
            assertThat(users).hasSize(1);
        }
    }

    @Nested
    @DisplayName("create")
    class Create {
        @Test
        @DisplayName("Should return the id from the Location header when the user is created")
        void returnsId() {
            // Arrange
            expectToken();
            server.expect(requestTo(USERS_URL)).andExpect(method(POST))
                    .andRespond(withStatus(HttpStatus.CREATED)
                            .location(java.net.URI.create(USERS_URL + "/new-id")));
            // Act
            final String id = keycloak.create(Map.of("username", "ada"));
            // Assert
            assertThat(id).isEqualTo("new-id");
        }

        @Test
        @DisplayName("Should throw DuplicateAccountUsernameException when Keycloak answers 409")
        void mapsConflict() {
            // Arrange
            expectToken();
            server.expect(requestTo(USERS_URL)).andRespond(withStatus(HttpStatus.CONFLICT));
            // Act / Assert
            assertThatThrownBy(() -> keycloak.create(Map.of("username", "ada")))
                    .isInstanceOf(DuplicateAccountUsernameException.class);
        }

        @Test
        @DisplayName("Should fail clearly when Keycloak returns no Location header")
        void failsWithoutLocation() {
            // Arrange
            expectToken();
            server.expect(requestTo(USERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
            // Act / Assert
            assertThatThrownBy(() -> keycloak.create(Map.of("username", "ada")))
                    .isInstanceOf(RestClientException.class)
                    .hasMessageContaining("no location");
        }
    }

    @Nested
    @DisplayName("update")
    class Update {
        @Test
        @DisplayName("Should propagate the error without logging the user when Keycloak answers 500")
        void propagatesServerError() {
            // Arrange
            expectToken();
            server.expect(requestTo(USER_URL)).andExpect(method(PUT))
                    .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
            // Act / Assert
            assertThatThrownBy(() -> keycloak.update("u1", Map.of("email", "ada@example.com")))
                    .isInstanceOf(HttpServerErrorException.class);
        }
    }

    @Nested
    @DisplayName("failure logging")
    class FailureLogging {
        @Test
        @DisplayName("Should log the operation, status and stack trace without the request when Keycloak answers 500")
        void logsStatusWithStackTrace() {
            // Arrange
            expectToken();
            server.expect(requestTo(USER_URL)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
            // Act
            assertThatThrownBy(() -> keycloak.update("u1", Map.of("email", "ada@example.com")))
                    .isInstanceOf(HttpServerErrorException.class);
            // Assert
            assertThat(logs.list).singleElement().satisfies(event -> {
                assertThat(event.getLevel()).isEqualTo(Level.WARN);
                assertThat(event.getFormattedMessage()).contains("update user").contains("500");
                assertThat(event.getFormattedMessage()).doesNotContain("ada@example.com");
                assertThat(event.getThrowableProxy().getClassName())
                        .isEqualTo(HttpServerErrorException.InternalServerError.class.getName());
            });
        }

        @Test
        @DisplayName("Should log once with the stack trace when the connection to Keycloak fails")
        void logsTransportFailure() {
            // Arrange
            server.expect(requestTo(TOKEN_URL)).andRespond(request -> {
                throw new java.io.IOException("connection refused");
            });
            // Act
            assertThatThrownBy(() -> keycloak.users()).isInstanceOf(ResourceAccessException.class);
            // Assert
            assertThat(logs.list).singleElement().satisfies(event -> {
                assertThat(event.getFormattedMessage()).contains("list users");
                assertThat(event.getThrowableProxy()).isNotNull();
            });
        }

        @Test
        @DisplayName("Should not log anything when the call succeeds")
        void logsNothingOnSuccess() {
            // Arrange
            expectToken();
            server.expect(requestTo(USERS_URL + "?max=1000"))
                    .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
            // Act
            keycloak.users();
            // Assert
            assertThat(logs.list).isEmpty();
        }
    }
}
