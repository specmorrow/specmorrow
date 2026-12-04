package com.specmorrow.infra.configuration.github;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class GitHubClientException extends ResponseStatusException {
    private final int statusCode;

    public GitHubClientException(final int statusCode) {
        super(
                HttpStatus.BAD_GATEWAY,
                "GitHub rejected the request or the repository is inaccessible (HTTP "
                        + statusCode
                        + ")");
        this.statusCode = statusCode;
    }

    public int statusCode() {
        return statusCode;
    }
}
