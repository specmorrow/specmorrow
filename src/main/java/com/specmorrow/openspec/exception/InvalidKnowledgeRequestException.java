package com.specmorrow.openspec.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** A knowledge request that breaks an input rule, such as depth above 2 or an oversized draft. */
public class InvalidKnowledgeRequestException extends ResponseStatusException {
    public InvalidKnowledgeRequestException(final String reason) {
        super(HttpStatus.BAD_REQUEST, reason);
    }
}
