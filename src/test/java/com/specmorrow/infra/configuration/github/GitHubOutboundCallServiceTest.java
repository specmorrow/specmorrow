package com.specmorrow.infra.configuration.github;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import feign.FeignException;
import feign.Request;
import feign.Response;
import feign.codec.ErrorDecoder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("GitHubOutboundCallService")
class GitHubOutboundCallServiceTest {
    private final GitHubOutboundCallService service = new GitHubOutboundCallService();

    private static FeignException failure(final int status, final Map<String, Collection<String>> headers) {
        final Request request = Request.create(Request.HttpMethod.GET, "https://api.github.com/x", Map.of(), null,
                StandardCharsets.UTF_8, null);
        // What Feign's default error decoder makes of the response; with Retry-After it is a RetryableException.
        return (FeignException) new ErrorDecoder.Default().decode("call", Response.builder().status(status).reason("x")
                .request(request).headers(headers).build());
    }

    @Nested
    @DisplayName("execute")
    class Execute {
        @Test
        @DisplayName("Should treat a 403 with Retry-After as a rate limit until the given time")
        void secondaryRateLimit() {
            // Arrange
            final FeignException limited = failure(403, Map.of("Retry-After", List.of("3600")));
            // Act / Assert
            assertThatThrownBy(() -> service.execute(() -> {
                throw limited;
            }))
                    .isInstanceOfSatisfying(GitHubRateLimitException.class, exception ->
                            assertThat(exception.retryAt()).isAfter(Instant.now().plusSeconds(3500)));
        }

        @Test
        @DisplayName("Should keep GitHub's retry time for a 429 with Retry-After")
        void primaryRateLimitTime() {
            // Arrange
            final FeignException limited = failure(429, Map.of("Retry-After", List.of("3600")));
            // Act / Assert
            assertThatThrownBy(() -> service.execute(() -> {
                throw limited;
            }))
                    .isInstanceOfSatisfying(GitHubRateLimitException.class, exception ->
                            assertThat(exception.retryAt()).isAfter(Instant.now().plusSeconds(3500)));
        }

        @Test
        @DisplayName("Should treat a 403 without rate-limit headers as a refusal")
        void permissionRefusal() {
            // Arrange
            final FeignException refused = failure(403, Map.of());
            // Act / Assert
            assertThatThrownBy(() -> service.execute(() -> {
                throw refused;
            }))
                    .isInstanceOfSatisfying(GitHubClientException.class, exception ->
                            assertThat(exception.statusCode()).isEqualTo(403));
        }
    }
}
