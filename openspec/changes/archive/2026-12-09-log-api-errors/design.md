# Design

## Decisions

1. **One resolver, not a logger per advice.** Four `*ValidationAdvice` classes render problem responses, and some controllers have none. A `HandlerExceptionResolver` ordered `HIGHEST_PRECEDENCE` sees every exception first, logs it, and returns `null` so the normal chain (advices, then Spring's defaults) still renders the response.
2. **4xx logs the problem `detail`, not the exception message.** The spec already keeps `detail` free of submitted content, so a warning line is safe. Only the method and path are added, not the query string.
3. **Everything else logs with the stack trace at `error`.** `com.specmorrow` is at `info`, so both levels reach the log without a config change.

## Risks / Trade-offs

- A stack trace can carry an exception message built from submitted values. It stays in the server log, as for any unhandled exception.
