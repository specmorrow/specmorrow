package com.specmorrow.review.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class DecisionReasonRequiredException extends ResponseStatusException {
    public static final String MESSAGE = "A reason is required to request changes or reject a requirement";

    public DecisionReasonRequiredException() {
        super(HttpStatus.BAD_REQUEST, MESSAGE);
    }
}
