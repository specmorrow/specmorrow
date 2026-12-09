# Proposal

## Why

A failed API call leaves nothing in the server log. The root logger is at `error`, so Spring's own warnings for a `ResponseStatusException` are hidden, and no handler logs an unexpected exception before Spring turns it into a generic 500. A user who sees "The decision could not be saved" has nothing to look up on the server.

## What Changes

- A `HandlerExceptionResolver` with the highest precedence logs every exception a controller throws, then lets the existing advices render the response. A client error (4xx) is logged at `warn` with method, path, status and the problem `detail`. Any other exception is logged at `error` with its stack trace.
- The response bodies do not change.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `service-error-handling`: API errors are logged on the server without echoing request content.

## Impact

- `src/main/java/com/specmorrow/infra/configuration/web/`, `CHANGELOG.md`.
- A 5xx stack trace may contain the exception message; it goes to the server log only, never to the response.
