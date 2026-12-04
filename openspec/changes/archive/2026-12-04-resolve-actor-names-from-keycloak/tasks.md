# Tasks

## 1. Agreement and contract

- [x] 1.1 Confirm scope with the user. Read sp-001, 014, 015, 017, 027 and 030. Draft ADR `sp-032` (drafted 2026-10-19, accepted 2026-12-04) (actor names are resolved from Keycloak at read time, not stored) and get it accepted.
- [x] 1.2 Update the `DecisionActorDto.displayName` description. Run `syncGeneratedOpenApi` and `verifyGeneratedOpenApi`.
- [x] 1.3 Create `verification.md`, mapping every scenario of SP-RV-0007, SP-RV-0013 and SP-C-0004 to a named endpoint or frontend test.

## 2. Resolver

- [x] 2.1 Add `AccountDirectory.nameOrSubject` with the shared `account-names` cache and the fallback on a missing account or a failed call. Unit-test name, username, missing account, failure, and that fallbacks are not cached.

## 3. Stop storing names

- [x] 3.1 Add `v1.8.xml`, which drops `decided_by_name`, `requested_by_name` and `author_name` and their audit columns. Include it in `changelog.xml`.
- [x] 3.2 Remove the name fields from `RequirementDecision`, `ChangeRequestThread` and `ChangeRequestMessage`. Remove `ReviewActors` and every name write in the record, import, thread-open, discussion, reply and status services.

## 4. Resolve on read

- [x] 4.1 Resolve names once per response in `RequirementDecisionQueryService` and `ChangeRequestThreadQueryService`, and in the record-decision and reply responses.
- [x] 4.2 Endpoint tests: summary and audit trail return the stubbed Keycloak name; a rename shows the new name; a missing account or a Keycloak failure returns the subject with 200; a reply returns the current name; imported decisions name the mapped account. Update existing tests that expect JWT claim names.
- [x] 4.3 Check that the analytics reviewer breakdown still groups by subject using the returned names. Adjust frontend tests only if fixtures relied on stored names.

## 5. Verification

- [x] 5.1 Run `openspec validate resolve-actor-names-from-keycloak --strict`, `./gradlew check`, `./gradlew integrationTest`, `npm test` and `npm run build`. Record the results and the ADR compliance summary.
