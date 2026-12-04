package com.specmorrow.openspec.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class InvalidOpenSpecImportException extends ResponseStatusException {
    public InvalidOpenSpecImportException(final String reason) {
        super(HttpStatus.BAD_REQUEST, reason);
    }
}
