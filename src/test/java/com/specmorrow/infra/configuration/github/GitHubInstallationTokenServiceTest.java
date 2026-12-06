package com.specmorrow.infra.configuration.github;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("GitHubInstallationTokenService")
class GitHubInstallationTokenServiceTest {
    @Mock
    private GitHubFeignClient client;
    private KeyPair firstAppKey;
    private KeyPair secondAppKey;
    private GitHubInstallationTokenService service;

    @BeforeEach
    void setUp() throws Exception {
        // Arrange
        final KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        firstAppKey = generator.generateKeyPair();
        secondAppKey = generator.generateKeyPair();
        final GitHubAppProperties properties =
                new GitHubAppProperties(
                        "http://localhost",
                        List.of(
                                new GitHubAppProperties.App("111", pem(firstAppKey)),
                                new GitHubAppProperties.App("222", pem(secondAppKey))));

        // Act
        service =
                new GitHubInstallationTokenService(
                        properties, client, new GitHubOutboundCallService());
    }

    @Nested
    @DisplayName("token")
    class Token {
        @Test
        @DisplayName(
                "Should exchange credentials from the selected app for a token scoped to one"
                        + " repository and its purpose")
        void usesSelectedAppKey() throws Exception {
            // Arrange
            when(client.createInstallationToken(
                            anyString(),
                            anyString(),
                            anyString(),
                            anyString(),
                            eq(37L),
                            anyMap()))
                    .thenReturn(Map.of("token", "installation-token"));

            // Act
            final String token = service.token("222", 37L, "specs", GitHubInstallationTokenService.Purpose.READ_PULL_REQUESTS);

            // Assert
            assertThat(token).isEqualTo("installation-token");
            final ArgumentCaptor<String> authorization =
                    ArgumentCaptor.forClass(String.class);
            verify(client)
                    .createInstallationToken(
                            authorization.capture(),
                            anyString(),
                            anyString(),
                            anyString(),
                            eq(37L),
                            eq(Map.of(
                                    "repositories", java.util.List.of("specs"),
                                    "permissions", Map.of("pull_requests", "read"))));
            verifyJwt(authorization.getValue(), "222", secondAppKey);
        }

        @Test
        @DisplayName("Should request contents and pull request write for the proposal purpose, for one repository only")
        void scopesProposalToolToWrite() {
            // Arrange
            when(client.createInstallationToken(anyString(), anyString(), anyString(), anyString(), eq(37L), anyMap()))
                    .thenReturn(Map.of("token", "installation-token"));

            // Act
            service.token("111", 37L, "specs", GitHubInstallationTokenService.Purpose.PROPOSE_CHANGE);

            // Assert
            verify(client).createInstallationToken(anyString(), anyString(), anyString(), anyString(), eq(37L),
                    eq(Map.of("repositories", List.of("specs"),
                            "permissions", Map.of("contents", "write", "pull_requests", "write"))));
        }

        @Test
        @DisplayName("Should reject an app that is not configured")
        void rejectsUnknownApp() {
            // Arrange
            // Act / Assert
            assertThatThrownBy(() -> service.token("unknown", 37L, "specs", GitHubInstallationTokenService.Purpose.READ_CONTENTS))
                    .isInstanceOf(GitHubClientException.class);
        }
    }

    @Nested
    @DisplayName("installationId")
    class InstallationId {
        @Test
        @DisplayName("Should resolve the selected App installation from its repository")
        void resolvesRepositoryInstallation() throws Exception {
            // Arrange
            when(client.getRepositoryInstallation(
                            anyString(),
                            anyString(),
                            anyString(),
                            anyString(),
                            eq("acme"),
                            eq("specs")))
                    .thenReturn(Map.of("id", 37));

            // Act
            final long installationId = service.installationId("222", "acme", "specs");

            // Assert
            assertThat(installationId).isEqualTo(37L);
            final ArgumentCaptor<String> authorization =
                    ArgumentCaptor.forClass(String.class);
            verify(client)
                    .getRepositoryInstallation(
                            authorization.capture(),
                            anyString(),
                            anyString(),
                            anyString(),
                            eq("acme"),
                            eq("specs"));
            verifyJwt(authorization.getValue(), "222", secondAppKey);
        }

        @Test
        @DisplayName("Should reject a repository installation response without an ID")
        void rejectsMissingInstallationId() {
            // Arrange
            when(client.getRepositoryInstallation(
                            anyString(),
                            anyString(),
                            anyString(),
                            anyString(),
                            eq("acme"),
                            eq("specs")))
                    .thenReturn(Map.of());

            // Act / Assert
            assertThatThrownBy(() -> service.installationId("222", "acme", "specs"))
                    .isInstanceOf(GitHubClientException.class);
        }
    }

    private void verifyJwt(final String authorization, final String appId, final KeyPair keyPair)
            throws Exception {
        final String[] jwt = authorization.substring("Bearer ".length()).split("\\.");
        final String claims =
                new String(Base64.getUrlDecoder().decode(jwt[1]), StandardCharsets.UTF_8);
        final Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(keyPair.getPublic());
        verifier.update((jwt[0] + "." + jwt[1]).getBytes(StandardCharsets.US_ASCII));
        assertThat(claims).contains("\"iss\":\"" + appId + "\"");
        assertThat(verifier.verify(Base64.getUrlDecoder().decode(jwt[2]))).isTrue();
        assertThat(authorization).doesNotContain(pem(keyPair));
    }

    private static String pem(final KeyPair keyPair) {
        final String encoded =
                Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                        .encodeToString(keyPair.getPrivate().getEncoded());
        return "-----BEGIN PRIVATE KEY-----\n" + encoded + "\n-----END PRIVATE KEY-----";
    }
}
