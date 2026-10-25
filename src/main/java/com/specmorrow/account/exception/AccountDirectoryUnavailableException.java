package com.specmorrow.account.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Keycloak could not answer an account lookup; the caller may retry. */
public class AccountDirectoryUnavailableException extends ResponseStatusException {
    public AccountDirectoryUnavailableException() {
        super(HttpStatus.SERVICE_UNAVAILABLE, "Account information is temporarily unavailable");
    }
}
