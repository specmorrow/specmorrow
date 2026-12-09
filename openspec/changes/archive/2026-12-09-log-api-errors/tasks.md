# Tasks

## 1. Implementation

- [x] 1.1 Add `ApiExceptionLogger` in `infra/configuration/web`.
- [x] 1.2 Unit test (`ApiExceptionLoggerTest`) and endpoint test (`ApiErrorLoggingTest`) for both scenarios.
- [x] 1.3 Changelog entry.

## 2. Verification

- [x] 2.1 `openspec validate log-api-errors`, `scripts/check-spec-conventions.sh`, `./gradlew check`, `./gradlew integrationTest`.
- [x] 2.2 After merge, archive this change.
