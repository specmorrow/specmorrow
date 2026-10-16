package com.specmorrow.account.exception;

import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.CONFLICT;

public class DuplicateAccountUsernameException extends ResponseStatusException {
    public DuplicateAccountUsernameException() {
        super(CONFLICT, "Username is already in use");
    }
}
