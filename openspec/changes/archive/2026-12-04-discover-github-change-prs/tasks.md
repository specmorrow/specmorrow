## 1. Contracts and prerequisites

- [x] 1.1 Review sp-026 and confirm prerequisite changes/requirement merge order; preserve existing IDs when synchronizing prerequisite specs.
- [x] 1.2 Define saved PR collection and manual sync operations in OpenAPI with source metadata, status, contention/error and idempotency contracts; regenerate Java and TypeScript.
- [x] 1.3 Extend review source selectors and generated DTOs for explicit baseline or PR revision scope; preserve existing baseline requests.
- [x] 1.4 Create verification.md mapping every delta scenario to a named endpoint, scheduler/persistence or frontend test.

## 2. PR discovery and immutable persistence

- [x] 2.1 Add read-only PR list/detail/changed-file operations to existing GitHub Feign boundary with pagination, bounded resilience and permission/rate-limit failures.
- [x] 2.2 Select only touched active change directories, handle renames/deletions, import full directory content at exact head and revalidate head/state; test same-repository and inaccessible fork heads and incomplete listings.
- [x] 2.3 Add timestamped single-DDL Liquibase changesets for PR metadata, revisions/files, collection state, sweep cursor, source anchors and explicit audit tables; retain baseline history and existing decisions.
- [x] 2.4 Implement atomic complete-generation publication, immutable revision reuse and lifecycle reconciliation; reject invalidated binding results and retain data on failure.
- [x] 2.5 Implement member-scoped saved reads and manual sync with durable scoped idempotency and safe problem responses; enforce external-reviewer scenario redaction.

## 3. Scheduling and concurrency

- [x] 3.1 Add UTC quarter-hour dispatcher with existing scheduling toggle and JDBC ShedLock, explicit dispatch lock durations and stable resumable cursor.
- [x] 3.2 Share per-binding lock and eight-minute end-to-end work budget between manual and scheduled imports; bound outbound retries/timeouts and publication, skip busy scheduled bindings, and expose manual contention.
- [x] 3.3 Add PostgreSQL-backed multi-instance lock, timer-toggle, deadline/no-late-write, crash-recovery, sweep-resumption and per-project failure-isolation tests; use controllable time instead of real interval waits.
- [x] 3.4 Document GitHub App permission changes, system audit actor, last attempt/success/error observability and operational lock/deadline limits.

## 4. Review and overview integration

- [x] 4.1 Extend decision anchors and eligibility checks for PR identity/head/lifecycle; test independent PR/baseline outcomes, changed/unchanged anchors and historical read-only revisions.
- [x] 4.2 Load saved PR collections through generated clients; render PR metadata, draft state, source content and separate freshness/error indicators using shared design-system components.
- [x] 4.3 Combine PR and main-only change entries with source-aware deduplication, stable ordering/counts, ten-entry preview and complete view; preserve default-branch baseline/archive content.
- [x] 4.4 Make Refresh invoke baseline and PR synchronization and handle each source independently, including busy, unavailable, stale, disconnected and project-switch states.
- [x] 4.5 Add frontend coverage for multiple PRs on one directory, main deduplication, ten-entry limit, draft/content navigation, mixed refresh outcomes, source-less baseline and late responses.

## 5. Verification and delivery

- [x] 5.1 Cover every HTTP scenario in operation-named src/itest classes with named API helpers and GitHub WireMock fixtures, including authentication, access, redaction, pagination, failure retention, idempotency and contention.
- [x] 5.2 Run openspec validate discover-github-change-prs and convention lint; run ./gradlew check integrationTest and frontend npm test/npm run build and record results in verification.md.
- [ ] 5.3 Review in an authenticated browser with an ordinary member and manager, checking fonts/panels, PR links, source provenance, Refresh and decision controls.
- [ ] 5.4 Accept sp-026 only through review, synchronize prerequisites before this delta, and archive after all scenario evidence is complete.
