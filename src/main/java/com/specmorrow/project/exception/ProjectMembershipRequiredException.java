package com.specmorrow.project.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class ProjectMembershipRequiredException extends ResponseStatusException {
    public ProjectMembershipRequiredException() {
        super(HttpStatus.FORBIDDEN, "Recording decisions requires project membership");
    }
}
