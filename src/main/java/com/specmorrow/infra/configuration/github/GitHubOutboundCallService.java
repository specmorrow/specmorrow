package com.specmorrow.infra.configuration.github;

import java.util.function.Supplier;

import feign.FeignException;
import org.springframework.resilience.annotation.ConcurrencyLimit;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class GitHubOutboundCallService {
    @Retryable(
            includes = GitHubTransientException.class,
            maxRetries = 3,
            delay = 250,
            jitter = 150,
            multiplier = 2.0,
            maxDelay = 5000)
    @ConcurrencyLimit(8)
    public <T> T execute(final Supplier<T> request) {
        try {
            return request.get();
        } catch (final RuntimeException failure) {
            Throwable cause = failure;
            while (!(cause instanceof FeignException) && cause.getCause() != null && cause.getCause() != cause) {
                cause = cause.getCause();
            }
            if (cause instanceof java.util.concurrent.TimeoutException || cause instanceof java.net.SocketTimeoutException) {
                throw new GitHubClientException(504);
            }
            if (!(cause instanceof FeignException exception)) {
                throw new GitHubClientException(502);
            }
            if (exception.status() == 429 || exception.status() == 403 && header(exception, "X-RateLimit-Remaining").equals("0")) {
                throw new GitHubRateLimitException(retryAt(exception));
            }
            if (exception.status() >= 500
                    || exception.status() == -1) {
                throw new GitHubTransientException();
            }
            throw new GitHubClientException(exception.status());
        }
    }
    private String header(final FeignException exception, final String name) {
        return exception.responseHeaders().entrySet().stream().filter(entry -> entry.getKey().equalsIgnoreCase(name))
                .flatMap(entry -> entry.getValue().stream()).findFirst().orElse("");
    }

    private java.time.Instant retryAt(final FeignException exception) {
        final java.time.Instant now = java.time.Instant.now();
        java.time.Instant retry = now.plusSeconds(60);
        final String after = header(exception, "Retry-After");
        try {
            if (!after.isBlank()) {
                retry = after.matches("[0-9]+") ? now.plusSeconds(Long.parseLong(after))
                        : java.time.ZonedDateTime.parse(after, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
            }
            final String reset = header(exception, "X-RateLimit-Reset");
            if (!reset.isBlank()) {
                final java.time.Instant resetAt = java.time.Instant.ofEpochSecond(Long.parseLong(reset));
                if (resetAt.isAfter(retry)) {
                    retry = resetAt;
                }
            }
        } catch (final RuntimeException invalidHeader) {
            return now.plusSeconds(60);
        }
        return retry.isAfter(now) ? retry : now.plusSeconds(60);
    }
}
