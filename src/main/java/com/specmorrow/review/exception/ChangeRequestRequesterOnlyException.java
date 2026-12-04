package com.specmorrow.review.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class ChangeRequestRequesterOnlyException extends ResponseStatusException {
    public ChangeRequestRequesterOnlyException() {
        super(HttpStatus.FORBIDDEN, "Only the member who requested the change can resolve or reopen it");
    }
}
