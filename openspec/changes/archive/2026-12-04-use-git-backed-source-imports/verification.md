# Verification: use-git-backed-source-imports

Date: 2026-10-16. The implementation went ahead on the user's explicit instruction while feasibility gates 1.2, 1.3 and 1.4 were still open; see "Open gates".

## Scenario to test mapping

| Requirement | Scenario | Test |
|---|---|---|
| App-authorized reusable bare source cache | First and subsequent imports | `GitSourceCacheTest.Fetch.createsThenFetchesIncrementally` |
| | Installation access is revoked | `SyncOpenSpecSnapshotTest.Sync.revokedAccessWithWarmCache` (endpoint) |
| | Different installation scope | `GitSourceCacheTest.Fetch.separatesInstallations` |
| | Credential cleanup | `GitSourceCacheTest.Fetch.persistsNoCredential`, `enforcesDeadline`, `stopsOnCancellation`, `failsOnInaccessibleRemote` |
| Exact Git revisions feed immutable database imports | Branch moves while reading source | `OpenSpecImportServiceTest.Fetch.importsSelectedShaAfterBranchMoves`, `failsWhenCommitUnavailable` |
| | Persist specs and changes | `SyncOpenSpecSnapshotTest.Sync.storesCompleteRevision` (endpoint), `OpenSpecImportServiceTest.Fetch.normalizesSupportedRoots`, `keepsExactContentAndHash` |
| | Invalid source file | `OpenSpecImportServiceTest.Fetch.rejectsSymlink`, `rejectsSubmodule`, `rejectsInvalidContent`, `rejectsInvalidPath`, `rejectsCollisions`, `rejectsLargeFile`; `SyncOpenSpecSnapshotTest.Sync.invalidRefreshRetainsSnapshot` (endpoint) |
| | PR ref changes or cannot be read | `SyncOpenSpecChangePullRequestsTest.Sync.incompleteHeadRetainsData`, `changedHeadDoesNotPublish` (endpoint); `PullRequestImportServiceTest.Fetch.rejectsMismatchedFetchedHead`, `failsOnInaccessibleHead` |
| | Binding changes during acquisition | `SyncOpenSpecSnapshotTest.Sync.disconnectDuringAcquisitionDoesNotPublish` (endpoint): the repository is disconnected when the Git fetch requests its token; the sync returns 404, the new commit is not published and the earlier snapshot stays readable. The PR path relies on the unchanged publication-time binding check in `PullRequestMutationService` and has no separate endpoint test. |
| History acquisition preserves prior-baseline semantics | Real prior text | `OpenSpecPriorSpecImportServiceTest.Fetch.readsBaselineAtParentOfArchiveCommit`, `fallsBackToRepositoryRoot`, `followsMergedHistory`, `readsBeforeArchiveMove`; `GetOpenSpecPriorSpecsTest.Get.returnsSavedPriorBaseline` (endpoint) |
| | Definitive absence | `OpenSpecPriorSpecImportServiceTest.Fetch.recordsDefinitiveUnavailability`; `GetOpenSpecPriorSpecsTest.Get.reportsUnavailableHistory` (endpoint) |
| | Incomplete history lookup | `OpenSpecPriorSpecImportServiceTest.Fetch.defersWhenCacheMissing`, `defersWhenCommitMissing`, `capsArchivesPerSync` |
| Disposable bounded caches preserve saved review evidence | Acquisition exceeds a limit | `GitSourceCacheTest.Fetch.enforcesStorageLimit`, `enforcesDeadline` |
| | Concurrent refresh and cleanup | `GitSourceCacheTest.EvictIdle.skipsCacheInUse`, `evictsOnlyIdleUnreferenced` |
| | Cache is lost | `SyncOpenSpecSnapshotTest.Sync.readsAfterCacheLoss` (endpoint); `GitSourceCacheTest.Read.rebuildsCorruptCache` |
| | Source history is rewritten or disconnected | `SyncOpenSpecSnapshotTest.Sync.reusesPriorBaselinesAcrossSnapshots` (rewritten history keeps saved prior text); `DisconnectGitHubRepositoryTest` (saved snapshots readable after disconnect) |

The existing endpoint tests still cover unauthorized access (`GetOpenSpecPriorSpecsTest.enforcesProjectAccess`, `SyncOpenSpecChangePullRequestsTest.scopeChecks`) and idempotent replay (`SyncOpenSpecSnapshotTest.sameCommitIsIdempotent`). They now run against real local Git remotes over `file://`.

## Task 4.4 endpoint coverage (2026-10-18)

Every item of task 4.4 maps to an endpoint test under `src/itest`, in the existing same-named operation test classes:

| Item | Endpoint test |
|---|---|
| Revoked access with warm cache | `SyncOpenSpecSnapshotTest.Sync.revokedAccessWithWarmCache` |
| Complete baseline persistence | `SyncOpenSpecSnapshotTest.Sync.storesCompleteRevision` |
| Failed refresh retains saved content | `SyncOpenSpecSnapshotTest.Sync.invalidRefreshRetainsSnapshot`; `SyncOpenSpecChangePullRequestsTest.Sync.failureRetainsCollection` |
| Unauthorized access | `GetOpenSpecPriorSpecsTest.Get.enforcesProjectAccess`; `SyncOpenSpecChangePullRequestsTest.Sync.scopeChecks`; `SyncOpenSpecSnapshotTest.Sync.requiresConnection` (no binding) |
| Idempotent replay | `SyncOpenSpecSnapshotTest.Sync.sameCommitIsIdempotent`; `SyncOpenSpecChangePullRequestsTest.Sync.importsAndReplays` |
| Stale-binding publication prevention | `SyncOpenSpecSnapshotTest.Sync.disconnectDuringAcquisitionDoesNotPublish` (new) |
| PR head mismatch / failure | `SyncOpenSpecChangePullRequestsTest.Sync.changedHeadDoesNotPublish`, `incompleteHeadRetainsData` |
| Prior-text reads | `GetOpenSpecPriorSpecsTest.Get.returnsSavedPriorBaseline`, `reportsUnavailableHistory`; `SyncOpenSpecSnapshotTest.Sync.reusesPriorBaselinesAcrossSnapshots` |
| Database reads after cache loss | `SyncOpenSpecSnapshotTest.Sync.readsAfterCacheLoss` |
| Database reads after disconnect | `DisconnectGitHubRepositoryTest.Disconnect.retainsHistory` |

No production code changed: the new test passed against the existing `OpenSpecSnapshotPersistenceService.saveSynced` binding check.

Checks for this step, run against the shared local Postgres in a separate schema with `-x composeUp -x composeDown`:

- `./gradlew integrationTest`: 119 tests in 40 classes, 0 failures, 0 errors.
- `./gradlew check -x verifyGeneratedOpenApi`: passes, including 130 unit tests, checkstyle, ArchUnit, the integration tests and the OpenAPI to itest name check (29 operations).
- `./gradlew check` without the exclusion fails in `verifyGeneratedOpenApi`. The only difference is the `@Generated(date = ...)` timestamp in the regenerated Java sources. No OpenAPI file changed in this step, so this failure is unrelated to the change.
- `openspec validate use-git-backed-source-imports`: valid, with 4 warnings (text above the first section, and three requirements over 500 characters).

## Checks run

- `openspec validate use-git-backed-source-imports`: valid.
- `./gradlew check`: passes. It covers unit tests, checkstyle and the OpenAPI to itest name check (25 operations).
- `./gradlew integrationTest`: 102 tests, 0 failures, 0 errors, against local Postgres, Keycloak and WireMock containers.
- Not run: the spec convention lint, and a frontend build. No frontend, OpenAPI, generated-client or schema files changed.

## Removed coverage

- `SyncOpenSpecSnapshotTest.retriesRateLimitedHistory` was removed. History no longer calls GitHub REST, so it cannot be rate-limited. Retryable history failures are covered by unit tests instead.
- The fork-head 403 case was replaced. PR source is now read from the base repository's `refs/pull/<n>/head`, so a fork that is inaccessible no longer blocks import. The test now covers a missing head ref and a head ref that does not match the PR metadata.

## Open gates

- **1.2:** no REST-versus-Git benchmark or monorepo measurement. Only the `requirements` clone was measured.
- **1.3:** the repository has no runtime image, so no Git version is pinned. Storage limits are enforced by polling the cache size every 200 ms and killing the fetch (`GitCommand`, `GitSourceCache.fetch`). This is not an OS quota: a fetch can overshoot by up to one poll interval of transfer.
- **1.4:** the specs of the earlier changes (`connect-github-baseline`, `discover-github-change-prs`, `store-archived-prior-specs`) are not reconciled or archived.
- **2.4:** needs a runtime image or deployment environment to pin Git and document private, replica-local cache storage.
- **5.1:** no verification against a deployed, App-authorized cold cache.
- **5.3:** spec sync and archive wait for 1.2 to 1.4, 2.4 and 5.1, and for agreement on the sp-025/sp-028 amendment.
