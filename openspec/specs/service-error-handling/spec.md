---
sidebar_label: Service Error Handling
---

# Service Error Handling Specification

## Purpose

RFC 9457 `application/problem+json` error responses via Spring-native
`ProblemDetail`, `ErrorResponseException`, and `ResponseEntityExceptionHandler`.

## Requirements

### Requirement: Domain exceptions are Spring `ErrorResponse`s

The system SHALL model service-layer domain errors as exceptions extending
`org.springframework.web.ErrorResponseException`, each carrying its own
`ProblemDetail` (HTTP status, title, and detail), rather than as plain
`RuntimeException`s mapped to a hand-built response body. Detail text SHALL reference only non-sensitive identifiers (internal refs, enum names) and SHALL NOT carry submitted
request detail or other sensitive content.

#### Scenario: A domain error is thrown from the service layer

- **WHEN** the service layer throws a domain exception (e.g. project not found, duplicate, invalid state)
- **THEN** the exception is an `ErrorResponseException` whose `ProblemDetail` declares the HTTP status, a title, and a PII-free detail

#### Scenario: A validation error accumulates multiple failures

- **WHEN** a validation exception is thrown after collecting more than one failure
- **THEN** its `ProblemDetail` sets an `errors` property listing every failure, and the exception exposes those failures via a `getErrors()` accessor

### Requirement: Framework renders problem+json automatically

The system SHALL rely on Spring's `ResponseEntityExceptionHandler` to render any thrown `ErrorResponse` as an `application/problem+json` response, without a per-exception handler
method. The response body SHALL carry the RFC 9457 member set: `type`, `title`, `status`, `detail`, plus any custom properties set on the
`ProblemDetail` (e.g. `errors`).

#### Scenario: An `ErrorResponseException` reaches the dispatcher

- **WHEN** a controller invocation propagates an `ErrorResponseException`
- **THEN** the response has the exception's status, `Content-Type: application/problem+json`, and a body populated from the exception's `ProblemDetail`

### Requirement: Error responses do not echo submitted request content

The system SHALL NOT reflect submitted request content back to the caller in error responses: `server.error.include-message`, `include-stacktrace`, and `include-binding-errors`
SHALL all be off, so a bean-validation binding failure does not echo the offending field names or values. The accumulated domain-validation `errors` list (from the module's
validation exception) is unaffected — it names fields, not submitted values.

#### Scenario: A bean-validation binding failure does not echo submitted values

- **WHEN** a request fails bean-validation binding
- **THEN** the response is a `400` whose body does not include the submitted field names or values from the binding errors

### Requirement: `ProblemDetail` serializes on the custom object mapper

The system SHALL register `ProblemDetailJacksonMixin` on its custom `@Primary`
object mapper so that `ProblemDetail` responses serialize with the flattened RFC 9457 member set (including custom properties). This is required because Spring registers the mixin
only on its own auto-configured mapper, which the custom `@Primary` mapper replaces.

#### Scenario: A `ProblemDetail` body is serialized

- **WHEN** a `ProblemDetail` (with custom properties such as `errors`) is written to the response
- **THEN** the standard members and the custom properties appear as flat top-level fields in the JSON body
