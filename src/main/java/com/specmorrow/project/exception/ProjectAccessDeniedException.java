package com.specmorrow.project.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class ProjectAccessDeniedException extends ResponseStatusException {
    public ProjectAccessDeniedException() {
        super(HttpStatus.FORBIDDEN, "Project membership cannot be managed by this caller");
    }
}
