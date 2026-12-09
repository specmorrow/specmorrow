## ADDED Requirements

### Requirement: API errors are logged on the server

The system SHALL log every exception that a controller throws before the response is rendered, without changing the response. A client error (a 4xx `ErrorResponse`) SHALL be logged at `warn` with the HTTP method, the request path (no query string), the status and the problem `detail`, and SHALL NOT log the exception message. Any other exception SHALL be logged at `error` with its stack trace.

#### Scenario: A client error is logged

- **WHEN** an API call fails with a 4xx `ErrorResponse`
- **THEN** a `warn` entry names the method, path, status and problem `detail`, and the response is unchanged

#### Scenario: An unexpected exception is logged

- **WHEN** a controller throws an exception that is not a 4xx `ErrorResponse`
- **THEN** an `error` entry carries the method, path and stack trace, and the response is still rendered by the existing handlers
