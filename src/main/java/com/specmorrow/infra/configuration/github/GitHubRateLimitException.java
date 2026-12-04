package com.specmorrow.infra.configuration.github;

import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class GitHubRateLimitException extends ResponseStatusException {
    private final Instant retryAt;

    public GitHubRateLimitException(final Instant retryAt) {
        super(HttpStatus.BAD_GATEWAY, "GitHub rate limit reached; retry after " + retryAt);
        this.retryAt = retryAt;
    }

    public Instant retryAt() {
        return retryAt;
    }
}
