package com.specmorrow.common.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * A concurrent request carrying the same {@code Idempotency-Key} won the claim on the
 * idempotency-key row first (spec.md "Creating and adding are idempotent by key"). The key is
 * reserved at the start of the transaction, so the losing request cannot also apply; it receives
 * this retryable {@code 409} and a retry observes the original request's outcome via the replay
 * path.
 */
public class ConcurrentIdempotentRequestException extends ErrorResponseException {
    public ConcurrentIdempotentRequestException() {
        super(HttpStatus.CONFLICT, body(), null);
    }

    private static ProblemDetail body() {
        final ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        problem.setTitle(HttpStatus.CONFLICT.getReasonPhrase());
        problem.setDetail(
                "A concurrent request with the same idempotency key is in progress; retry to"
                        + " observe its result");
        return problem;
    }
}
