package com.specmorrow.openspec.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class GitHubConnectionNotFoundException extends ResponseStatusException {
    public GitHubConnectionNotFoundException() {
        super(HttpStatus.NOT_FOUND, "GitHub repository is not connected");
    }
}
