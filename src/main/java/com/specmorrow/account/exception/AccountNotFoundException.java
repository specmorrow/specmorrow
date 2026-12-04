package com.specmorrow.account.exception;

import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.NOT_FOUND;

public class AccountNotFoundException extends ResponseStatusException {
    public AccountNotFoundException() {
        super(NOT_FOUND, "Account not found");
    }
}
