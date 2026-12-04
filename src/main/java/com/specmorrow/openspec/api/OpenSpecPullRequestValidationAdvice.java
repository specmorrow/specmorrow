package com.specmorrow.openspec.api;

import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice(assignableTypes = OpenSpecPullRequestController.class)
public class OpenSpecPullRequestValidationAdvice extends ResponseEntityExceptionHandler {
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            final MethodArgumentNotValidException exception,
            final HttpHeaders headers,
            final HttpStatusCode status,
            final WebRequest request) {
        final List<String> errors =
                exception.getBindingResult().getAllErrors().stream()
                        .map(
                                error ->
                                        error.getDefaultMessage() == null
                                                ? "Request validation failed"
                                                : error.getDefaultMessage())
                        .toList();
        final ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle("Request validation failed");
        problem.setDetail("The request contains invalid values");
        problem.setProperty(
                "errors", errors.isEmpty() ? List.of("Request validation failed") : errors);
        return handleExceptionInternal(exception, problem, headers, status, request);
    }
}
