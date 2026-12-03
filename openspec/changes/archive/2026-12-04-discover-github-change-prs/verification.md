# PR discovery verification

Implementation scenario map. Java endpoint and JDBC tests live under `src/itest/java/com/specmorrow/openspec/`; supplementary importer/sweep/redaction tests live under `src/test/java/com/specmorrow/openspec/service/`. UI tests live in `frontend/src/app/project-overview/`.

| Capability | Scenario | Evidence |
| --- | --- | --- |
| openspec | Discover multiple change PRs across pages | SyncOpenSpecChangePullRequestsTest.Sync.paginatesRemotePrs |
| openspec | Rename or delete change content | SyncOpenSpecChangePullRequestsTest.Sync.renamesAndDeletedDirectories |
| openspec | Required PR permission is missing | SyncOpenSpecChangePullRequestsTest.Sync.failureRetainsCollection |
| openspec | Import and repeat a PR head | SyncOpenSpecChangePullRequestsTest.Sync.importsAndReplays; repeated revisions also exercised by failureRetainsCollection |
| openspec | Head changes during retrieval | SyncOpenSpecChangePullRequestsTest.Sync.changedHeadDoesNotPublish |
| openspec | A collection import is incomplete | SyncOpenSpecChangePullRequestsTest.Sync.incompleteHeadRetainsData; PullRequestImportServiceTest.Fetch.rejectsCappedFiles (supplementary) |
| openspec | A later head changes one requirement | PullRequestDecisionTest.Record.headUpdateRetainsUnchangedAnchors; historical raw-file read included |
| openspec | A known PR closes or merges | SyncOpenSpecChangePullRequestsTest.Sync.closesPr |
| openspec | Connection changes during retrieval | PullRequestSchedulingTest.Discover.bindingInvalidation (HTTP sync boundary) |
| openspec | One project's discovery fails | PullRequestSweepServiceTest.Sweep.resumesAndIsolatesFailures |
| openspec | A member refreshes PR changes | SyncOpenSpecChangePullRequestsTest.Sync.importsAndReplays |
| openspec | Unauthorized PR access | SyncOpenSpecChangePullRequestsTest.Sync.scopeChecks; ListOpenSpecChangePullRequestsTest.ListSaved.requiresAuthentication / noCollection |
| openspec | Manual and scheduled synchronization overlap | SyncOpenSpecChangePullRequestsTest.Sync.lockContention (real JDBC lock) |
| openspec | A manual request is retried | SyncOpenSpecChangePullRequestsTest.Sync.importsAndReplays / scopeChecks |
| openspec | A failed request is retried | SyncOpenSpecChangePullRequestsTest.Sync.failureRetainsCollection |
| openspec | External reviewer reads PR content | SyncOpenSpecChangePullRequestsTest.Sync.externalReviewerRedaction |
| project | Snapshot contains several content types | snapshot-summary.spec.ts: Snapshot contains several content types; existing component empty-category assertions |
| project | Example headings appear in code | snapshot-summary.spec.ts: Example headings appear in code; existing component empty-category assertions |
| project | A content category is absent | snapshot-summary.spec.ts: A content category is absent; existing component empty-category assertions |
| project | PR candidates and main changes overlap | project-overview.spec.ts: PR candidates and main changes overlap |
| project | Member refreshes a connected project | project-overview.spec.ts: Member refreshes a connected project (existing named scenario regression) |
| project | Manager opens settings | project-overview.spec.ts: Manager opens settings (existing named scenario regression) |
| project | Refresh fails | project-overview.spec.ts: Refresh fails (existing named scenario regression) |
| project | No snapshot exists | project-overview.spec.ts: No snapshot exists (existing named scenario regression) |
| project | Repository is disconnected | project-overview.spec.ts: Repository is disconnected (existing named scenario regression) |
| project | Snapshot read fails | project-overview.spec.ts: Snapshot read fails (existing named scenario regression) |
| project | Project changes during loading | project-overview.spec.ts: Project changes during loading (existing named scenario regression) |
| project | Refresh discovers a new PR while main is unchanged | project-overview.spec.ts: Refresh discovers PRs even when the default branch is unchanged |
| project | Only one refresh source succeeds | project-overview.spec.ts: Only baseline refresh succeeds / Only PR refresh succeeds |
| project | Preview many changes | project-overview.spec.ts: PR preview limit; Overview previews are limited to ten changes |
| project | Browse a PR-backed change | project-overview.spec.ts: Browse PR without baseline |
| review | Two PRs contain identical requirements | PullRequestDecisionTest.Record.isolatesPrDecisions |
| review | A PR head changes | PullRequestDecisionTest.Record.headUpdateRetainsUnchangedAnchors |
| review | Historical revision receives a decision request | PullRequestDecisionTest.Record.isolatesPrDecisions / headUpdateRetainsUnchangedAnchors |
| service-scheduling | Two nodes receive the same trigger | PullRequestSchedulingTest.Discover.competingNodeSkips (scheduler proxy + JDBC) |
| service-scheduling | A project exceeds its execution budget | PullRequestSchedulingTest.Discover.deadlinePreventsLatePublication |
| service-scheduling | A sweep exceeds its dispatch budget | PullRequestSweepServiceTest.Sweep.expiredBudget / resumesAndIsolatesFailures |
| service-scheduling | Scheduled and manual synchronization compete | SyncOpenSpecChangePullRequestsTest.Sync.lockContention; PullRequestSchedulingTest.Discover.competingNodeSkips |
| service-scheduling | Scheduling is disabled | PullRequestSchedulingTest.Discover.schedulingDisabled; deadlinePreventsLatePublication proves manual operation remains available |
| service-scheduling | A node crashes during import | PullRequestSchedulingTest.Discover.expiredLeaseRecovery / deadlinePreventsLatePublication; acquisition uses a second provider and committed UTC clock change |

## Additional regressions

- `pull-request-client.spec.ts`: generated typed form-exploded filters serialize to the original flat query string; `validatesTypedFilter` verifies errors[] problem responses.
- `honorsRateLimit`: persisted Retry-After prevents an immediate remote retry.
- `ScenarioRedactionTest`: scenario subheadings cannot reopen hidden scenario content.
- UI tests cover separate PR failures, baseline failures, preview/all views, missing baseline without invented figures, and late project responses.
- Importer unit tests cover all pages, archive/inherited exclusion, renamed/wholly deleted directories, draft/non-default branch metadata and GitHub's changed-file cap.

## Validation

- `./gradlew syncGeneratedOpenApi check integrationTest`: PASS. 80 unit tests, 76 integration tests and 2 architecture tests; generated API freshness, Checkstyle and naming coverage for all 23 operations pass.
- Frontend `npm test` using Node22: PASS,97tests across14files.
- Frontend `npm run build` using Node22 and NG_BUILD_MAX_WORKERS=2: PASS. Existing landing-page CSS budget warning remains (7.62kB versus6kB); PR styles introduce no new build warning.
- `openspec validate discover-github-change-prs`: PASS; delta spec convention lint: PASS.
- Authenticated browser verification is blocked as described below. Local frontend listeners were observed but no backend listener on port5002; no live runtime/deployment success is claimed.

## Outstanding

- Authenticated ordinary-member and manager browser review: Chrome and Brave both return `cgWindowNotFound`; no browser surfaces are exposed through computer-use inventory. No screenshots or browser success are claimed.
- ADR sp-026 remains proposed. Prerequisite changes have outstanding verification; synchronize their accepted requirements before this change can be archived. No prerequisites are silently marked verified or archived.
- No live GitHub discovery was triggered against the user's repository; deployment installation must have Pull requests: read in addition to Contents: read.

## ADR Compliance

Scoped review covers sp-001/002/003/008, sp-004/014/018, sp-005/006/007, sp-009/010/011/015/019, sp-013/017/025, sp-016/020/021, and sp-022/023/024. Shared JDBC ShedLock is reused; schemas are additive; exact PR source and decisions stay isolated from baseline. Proposed sp-026 is not treated as accepted. This is not a repository-wide compliance claim.

### Live retry verification — 2026-10-16

Signed-in manager browser successfully loaded 27 saved open proposals (including PR #188), with last successful PR sync at 14:11:31Z. No GitHub permissions change was required. The original generic failure cause was not established. Retry PR changes now starts remote PR discovery instead of re-reading the saved error. Persisted errors distinguish import validation, authentication/access, rate limits and timeouts without exposing credentials. Endpoint retention assertions and the frontend retry regression pass. `./gradlew check integrationTest`, 98 frontend tests, frontend production build and OpenSpec validation passed; the build retains the existing landing-page CSS budget warning. Ordinary-member browser review remains pending.

Overview simplification: existing rendering and refresh tests now verify hidden operational diagnostics and the compact retry warning; 98 frontend tests, production build and OpenSpec validation pass. Signed-in Brave confirms the simplified overview retains 27 proposals.

### Scheduled warning flood regression — 2026-10-16

394 fixture bindings (acme/specs with known fake App/installation IDs) were active in the shared development schema and produced HTTP 401 each sweep. Soft-deactivated those exact fixture bindings; the real repository remains active. Integration tests now default to a separate specmorrow_itest schema, created on connection. Confirmed after full tests: one active public-schema binding, test fixtures only in the test schema. GitHub methods now all use the existing 30-second call timeout; the new endpoint scenario `SyncOpenSpecChangePullRequestsTest.Sync.slowGitHubResponse` reproduced failure under the one-second default and passes with a 1.5-second response. Scheduled warnings include binding/repository and safe exception type. `./gradlew syncGeneratedOpenApi check integrationTest` and OpenSpec validation pass.

After restarting the IDE backend, real repository discovery completed successfully at 14:29:15Z (started 14:27:25Z), cleared the saved error, and retained 27 open proposals in the signed-in browser. A subsequent quarter-hour timer tick was not separately observed.
