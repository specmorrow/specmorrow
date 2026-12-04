package com.specmorrow.account.exception;

import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.CONFLICT;

public class AccountSelfDisableException extends ResponseStatusException {
    public AccountSelfDisableException() {
        super(CONFLICT, "You cannot disable your own account");
    }
}
