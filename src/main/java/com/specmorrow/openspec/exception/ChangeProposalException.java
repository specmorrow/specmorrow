package com.specmorrow.openspec.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** A change proposal that cannot go ahead for a reason the requester can act on (SP-K-0013 to SP-K-0016). */
public class ChangeProposalException extends ResponseStatusException {
    public ChangeProposalException(final HttpStatus status, final String reason) {
        super(status, reason);
    }
}
