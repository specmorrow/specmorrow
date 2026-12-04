package com.specmorrow.infra.configuration.github;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("GitHubRepositoryReadService")
class GitHubRepositoryReadServiceTest {
    @Mock
    private GitHubFeignClient client;
    @Mock
    private GitHubInstallationTokenService installationTokens;

    @Nested
    @DisplayName("verifyRepository")
    class VerifyRepository {
        @Test
        @DisplayName("Should return the repository identity and resolved default-branch commit")
        void returnsRepositoryHead() {
            // Arrange
            when(installationTokens.token(org.mockito.ArgumentMatchers.eq("app-22"), org.mockito.ArgumentMatchers.eq(491L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn("installation-token");
            when(client.getRepository(
                            anyString(),
                            anyString(),
                            anyString(),
                            anyString(),
                            eq("acme"),
                            eq("requirements")))
                    .thenReturn(Map.of("id", 812L, "default_branch", "main"));
            when(client.listCommits(
                            anyString(),
                            anyString(),
                            anyString(),
                            anyString(),
                            eq("acme"),
                            eq("requirements"),
                            eq("main"),
                            eq(1)))
                    .thenReturn(List.of(Map.of("sha", "0123456789abcdef")));
            final GitHubRepositoryReadService service =
                    new GitHubRepositoryReadService(
                            client, installationTokens, new GitHubOutboundCallService());

            // Act
            final GitHubRepositoryReadService.RepositoryHead result =
                    service.verifyRepository("app-22", 491L, "acme", "requirements");

            // Assert
            assertThat(result.repositoryId()).isEqualTo(812L);
            assertThat(result.defaultBranch()).isEqualTo("main");
            assertThat(result.headSha()).isEqualTo("0123456789abcdef");
            verify(client)
                    .getRepository(
                            "Bearer installation-token",
                            "application/vnd.github+json",
                            "SpecMorrow",
                            "2022-11-28",
                            "acme",
                            "requirements");
        }
    }
}
