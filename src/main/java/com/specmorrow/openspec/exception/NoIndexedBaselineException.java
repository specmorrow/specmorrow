package com.specmorrow.openspec.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** The project is accessible but has no fully indexed baseline yet (SP-K-0003). */
public class NoIndexedBaselineException extends ResponseStatusException {
    public NoIndexedBaselineException() {
        super(HttpStatus.CONFLICT, "No baseline is available for this project yet");
    }
}
