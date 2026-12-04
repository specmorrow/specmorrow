package com.specmorrow.infra.configuration.github;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Retried by GitHubOutboundCallService; once retries are exhausted it must still render as a 502 problem, not a 500. */
public class GitHubTransientException extends ResponseStatusException {
    public GitHubTransientException() {
        super(HttpStatus.BAD_GATEWAY, "GitHub request failed temporarily; try again later");
    }
}
