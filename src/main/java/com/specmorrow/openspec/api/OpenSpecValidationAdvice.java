package com.specmorrow.openspec.api;

import java.util.List;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Invalid path parameters, such as an archive name, are a client error rather than a server failure. */
@RestControllerAdvice(assignableTypes = OpenSpecController.class)
public class OpenSpecValidationAdvice {
    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(final ConstraintViolationException exception) {
        final List<String> errors = exception.getConstraintViolations().stream()
                .map(ConstraintViolation::getMessage)
                .toList();
        final ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problem.setTitle("Request validation failed");
        problem.setDetail("The request contains invalid values");
        problem.setProperty("errors", errors.isEmpty() ? List.of("Request validation failed") : errors);
        return problem;
    }
}
