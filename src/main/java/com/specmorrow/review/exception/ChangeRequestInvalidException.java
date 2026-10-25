package com.specmorrow.review.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class ChangeRequestInvalidException extends ResponseStatusException {
    public ChangeRequestInvalidException(final String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}
