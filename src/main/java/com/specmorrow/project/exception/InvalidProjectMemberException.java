package com.specmorrow.project.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class InvalidProjectMemberException extends ResponseStatusException {
    public InvalidProjectMemberException() {
        super(HttpStatus.BAD_REQUEST, "Member subject must contain 1 to 255 characters");
    }
}
