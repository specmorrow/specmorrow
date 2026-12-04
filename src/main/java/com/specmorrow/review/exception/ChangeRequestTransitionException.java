package com.specmorrow.review.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class ChangeRequestTransitionException extends ResponseStatusException {
    public ChangeRequestTransitionException() {
        super(HttpStatus.CONFLICT, "The thread's current status does not allow this change");
    }
}
