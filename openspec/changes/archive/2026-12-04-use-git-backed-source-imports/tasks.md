## 1. Feasibility and agreement

- [x] 1.1 Read the applicable ADRs and linked decisions listed in design.md; map all callers of the baseline, prior-spec, and PR import methods and existing fixtures/configuration.
- [ ] 1.2 Benchmark current REST import versus cold Git acquisition, warm fetch, and local history on a requirements repository and representative monorepo; record time, transfer bytes, disk usage and exact file/hash parity without committing private source.
- [ ] 1.3 Confirm native Git runtime/version, noninteractive secret delivery, hard storage quota mechanism, process cancellation and request deadline compatibility; set explicit numeric limits and cleanup retention in this design/spec before implementation.
- [ ] 1.4 Reconcile active prerequisite specs and the 30/100 archived-history limit discrepancy; agree an ADR amendment for sp-025/sp-028 and this proposal before implementation. Preserve separate outstanding feature-verification gates.

## 2. Private Git acquisition

- [x] 2.1 Add the smallest shared Git source reader used by existing import services; use argument-vector execution, verified HTTPS origin, isolated Git configuration and ephemeral credentials with cleanup on every exit path.
- [x] 2.2 Implement scoped bare cache initialization, atomic first publication, incremental fetch and exact-SHA verification for default branch and PR head refs. Verify current remote access for every new sync even with warm objects.
- [x] 2.3 Add per-cache locking, bounded output/concurrency/deadlines, hard disk bounds during acquisition, corrupt/partial-cache recovery and idle cleanup without evicting active or still-referenced caches.
- [ ] 2.4 Add pinned runtime Git and startup-validated cache configuration to development/deployment environments; document private storage, replica-local caches and safe operational diagnostics.

## 3. Existing import integration

- [x] 3.1 Replace OpenSpecImportService's REST tree/blob acquisition with exact local Git reads while preserving every existing validator, file selector, empty-import rule, byte/count limit, sorting and hash; reject recognized symlink/submodule entries.
- [x] 3.2 Feed complete recognized spec, active-change and archive file sets into existing snapshot persistence; retain fetch-before-claim ordering, atomic publication, idempotency and active-binding checks. Do not add tables or delete saved content.
- [x] 3.3 Replace prior-spec history acquisition with selected-commit-reachable traversal; preserve first-parent/archive semantics, saved-result reuse, definitive absence and retryable failure distinction under the agreed budget.
- [x] 3.4 Switch PR source reads to verified exact head objects while retaining REST metadata, lifecycle, scheduled discovery, independent revision/decision scope and last-successful-generation behavior.
- [x] 3.5 Remove unused REST source/history methods and configuration after searching all callers; retain metadata/token API methods. Confirm no frontend, OpenAPI, generated-client or schema changes are required.

## 4. Scenario verification

- [x] 4.1 Map every scenario in specs/git-source-cache/spec.md to a named test before declaring completion; record the final mapping and results in verification.md.
- [x] 4.2 Cover first/warm acquisition, separate installation scopes, credentials on success/failure/timeout/cancellation, concurrent fetch/eviction, quota/deadline failures and corrupt-cache rebuild with local Git fixtures and transport/process tests.
- [x] 4.3 Cover file/hash parity, branch movement, invalid UTF-8/path/collision/size, recognized symlink/submodule rejection, root/merge/rename/rewritten history, definitive absence and transient history failure in importer tests.
- [x] 4.4 Add endpoint-level coverage under src/itest for revoked access with warm cache, complete baseline persistence, failed refresh retaining saved content, unauthorized access, idempotent replay, stale-binding publication prevention, PR head mismatch/failure, prior-text reads and database reads after cache loss/disconnect. Reuse existing same-named operation test classes.
- [x] 4.5 Run openspec validate use-git-backed-source-imports, spec convention lint, relevant tests, ./gradlew check and ./gradlew integrationTest; record any unavailable checks as unverified.

## 5. Rollout and closure

- [ ] 5.1 Verify cold-cache deployment and refresh against representative App-authorized repositories; compare persisted file hashes and archived before-text, inspect resource limits and credential-free diagnostics, and verify saved reads with Git unavailable.
- [x] 5.2 Document rollback to the previous application version without schema/data changes; retain snapshots and decisions through cache cleanup.
- [ ] 5.3 Sync prerequisite/delta specs in dependency order and archive only after required checks and acceptance are complete; report ADRs checked and any exceptions.
