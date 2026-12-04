package com.specmorrow.common.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * The same {@code Idempotency-Key} arrived with content that doesn't match what it was first
 * claimed under (service-idempotency spec: "A key match replays the original outcome" is
 * conditioned on the content matching too). This is a client bug, not a retry — nothing is
 * executed, and the original result is not disclosed.
 */
public class IdempotencyKeyReusedException extends ErrorResponseException {
    public IdempotencyKeyReusedException() {
        super(HttpStatus.CONFLICT, body(), null);
    }

    private static ProblemDetail body() {
        final ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        problem.setTitle(HttpStatus.CONFLICT.getReasonPhrase());
        problem.setDetail("This idempotency key was already used for different content");
        return problem;
    }
}
