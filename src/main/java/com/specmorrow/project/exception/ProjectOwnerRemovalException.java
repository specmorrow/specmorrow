package com.specmorrow.project.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class ProjectOwnerRemovalException extends ResponseStatusException {
    public ProjectOwnerRemovalException() {
        super(HttpStatus.BAD_REQUEST, "The project owner cannot be removed");
    }
}
