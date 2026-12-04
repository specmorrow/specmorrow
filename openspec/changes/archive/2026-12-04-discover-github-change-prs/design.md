## Context

Refresh currently resolves the repository's default-branch head, imports its tree/blobs, and updates an immutable baseline snapshot. A connected project's saved snapshot has one active change even though further changes can exist in PR branches. ShedLock, its JDBC lock provider using database time, the lock table, and `scheduling.enabled` already exist.

This change builds on pending `connect-github-baseline`, `add-project-overview`, `rendered-spec-detail`, and `add-change-decisions`. Their requirements must be synchronized before this change is archived; project MODIFIED blocks below reference the complete requirements in `add-project-overview`.

Applicable ADRs: sp-001/002/003/008 (scenario-level endpoint tests, typed list filters and fixtures), sp-004/014/018 (mutation and query services, module boundaries, transactional persistence), sp-005/006/007 (spec references, validation, mapping), sp-009/010 (existing prefixes and append-only IDs), sp-011/015/019 (DTOs, generated contracts, scoped access), sp-013/017/025 (idempotency, credentials, immutable imports), sp-016/020/021 (additive Liquibase schema and retained audit history), sp-022/023/024 (pinned dependencies, shared UI, explicit Java types). Proposed sp-026 extends source provenance; accepted decisions remain authoritative.

## Goals / Non-Goals

**Goals:** Discover reviewable OpenSpec change PRs automatically every 15 minutes and through Refresh; read exact saved PR content; show truthful source and sync state; isolate review decisions between PRs.

**Non-Goals:** GitHub writes, merge automation, GitHub review submission, webhooks, closed-PR backfill, per-reviewer voting, or a new scheduler/queue dependency. The periodic job discovers PRs; periodic baseline refresh is not added.

## Decisions

### Discover changed directories, not every directory on a branch

Use the existing installation-token/Feign boundary. List all open PR pages for the bound repository, regardless of target branch, including drafts. For each PR, list changed-file pages and match markdown files within active `openspec/changes/<name>/` or root `changes/<name>/`, excluding archive subtrees. Honor both current and previous filename on renames. A matching changed path selects the change directory; import its complete surviving markdown files at the resolved PR head, not just the changed files. Never import unrelated active changes merely inherited from main. A directory deleted entirely at the head is not an active candidate.

Resolve PR number, title, canonical HTTPS URL, draft state, base/head refs, head repository identity and full head SHA. Recheck PR state/head after enumeration/import; if they changed, discard that attempt and retry on a later sync rather than combining versions. Read same-repository heads by commit; for forks, use only API access authorized by the existing installation, and report an unavailable PR import if it cannot read the exact head. Never add a personal token or silently substitute main. Do not execute source content.

GitHub file enumeration has limits; exhaust pagination, reject truncated trees and detect the documented file-list cap instead of assuming completeness. Missing Pull requests: read permission is an actionable configuration error, not an empty list. Honor Retry-After/rate-limit reset without tight retries; reuse client-specific bounded retries, concurrency limits and request timeouts.

### Preserve baseline provenance and publish complete PR generations

Keep `OpenSpecSnapshot` as default-branch baseline history. Add project/binding/repository-scoped PR records and immutable imported revisions keyed by PR number and head SHA, with normalized files and hashes. Revision file sets use an immutable serialized generated DTO payload rather than a separate file entity/table. Collection generations retain the metadata/lifecycle view in an audited payload; this reuses the existing JSON mapper and avoids per-file JPA machinery. Metadata/lifecycle updates use audited domain entities and existing deletion bases. Store a last successful PR collection generation and last attempt/error separately. Fetch and validate remotely before a short atomic persistence phase publishes the complete generation. A partial PR/page failure keeps the previous generation visible with stale/error status; an initial failure is unavailable, not zero changes. Repeated heads reuse immutable content. Head changes create revisions; prior revisions and decision events remain readable.

After a complete successful enumeration, missing previously imported PRs are resolved individually as closed or merged and excluded from active entries. Removed change directories cease to be active. Failure to resolve lifecycle blocks publication rather than guessing closure. Retain previously discovered closed/merged PR history without treating it as an archived OpenSpec directory. Recheck the binding identity and active state at commit: disconnect/replacement during fetch invalidates the result.

### Schedule every fifteen minutes with bounded lock ownership

Reuse the existing JDBC provider and database time. Trigger at UTC `0 */15 * * * *`, gated by the existing `scheduling.enabled`. Use a named ShedLock `github-change-pr-discovery` so only one node dispatches each tick; use `lockAtLeastFor=PT1M` and `lockAtMostFor=PT14M`. Stop the dispatch loop after 12 minutes; start no additional project after that deadline, and shorten the final per-binding work budget to the remaining dispatch budget. Use stable project iteration with a persisted cursor so a long sweep resumes on the next tick without starving later projects.

Both the job and manual PR refresh acquire the same per-binding JDBC ShedLock through the existing provider (`github-change-pr-sync-<binding-id>`; never exposed through the API). Set its maximum lifetime to 10 minutes and enforce an end-to-end work deadline of 8 minutes, including bounded HTTP retries and database publication, with cancellation and no publication after that deadline. The scheduler skips busy bindings; manual refresh returns a safe in-progress result and retains current data. Check deadlines before remote calls and persistence; timeout tests must prove writes cannot occur after lock ownership expires. Do not rely on lock expiry alone to cancel code. Failure of one binding is isolated and advances the cursor; a due retry occurs on a subsequent tick. Read-only domain outcomes remain idempotent even after a crashed node releases its lease.

### Use the same synchronization path for scheduled and manual discovery

Keep the current baseline-sync operation and its idempotency semantics unchanged. Add a member-scoped PR sync operation, `syncOpenSpecChangePullRequests`, and a saved collection read, `listOpenSpecChangePullRequests`, under the project reference. The UI's single Refresh invokes both sync operations, reloads their saved results, and reports baseline and PR failures independently. Scheduler calls the same PR synchronization collaborator using the stored binding and the existing `specmorrow` system audit actor, without manufacturing user credentials or an HTTP idempotency key. External reviewers receive requirement text only with scenario redaction enforced on all PR content and review API responses under sp-017. Member access is checked on manual reads/writes; controller checks are not bypassed by exposing the scheduler's internal entrypoint.

Declare contracts in OpenAPI and regenerate Java/TypeScript. Group the four saved-collection query fields in a reusable form-exploded filter DTO under sp-002; keep the same flat wire parameters. The installed TypeScript generator nests exploded objects, so the existing generation post-processing step flattens this operation's filter with an explicit upgrade assertion; a wire-level client test checks the result. No generated output is edited by hand. DTOs carry PR source metadata, saved head SHA, normalized change paths/files, last successful/attempt times, and safe source-specific error state. API paths use project internal references and a PR-number and immutable repository query/body fields, never a database identifier or external identity in a path. PR sync accepts optional Idempotency-Key; after access/scope checks, completed attempts replay the original scoped outcome. Remote failures do not reserve the key. In-progress is a documented 409 problem response; same-scope changed-key-content is 409 and cross-scope lookup remains 404.

### Show sources separately while keeping one active-change list

Retain baseline specs and archives from main. Active entries include PR candidates and main-only changes, keyed by source and normalized directory. Suppress a main-only card when a successfully imported open PR owns the same directory; two PRs touching the same directory remain separate cards. Sort PR entries by GitHub updated time descending, then PR number and path; main-only entries follow in path order. Count entries after deduplication. Preview at most ten; All changes exposes every entry. The UI separately identifies baseline provenance and PR synchronization provenance because they are no longer one snapshot. Stale PR data stays visibly stale; no successful baseline refresh clears a PR error. Closed/merged PRs leave the active list after successful discovery; Archives remains the baseline's archive list.

Reuse shared tokens, panels and rendered specification view; add PR number/title/draft badge/link and source commit without redesigning the page. A candidate can be opened with only a successful PR generation even if no baseline is saved. Opening a page reads persisted data and does not trigger GitHub traffic.

### Keep decisions isolated between PRs

Extend existing review operations with an explicit source selector: baseline commit or repository/PR number/head revision. PR decisions include PR identity in the anchor alongside project, repository, full file path, exact heading and section hash. Identical content in different PRs does not share decisions. Unchanged sections within the same PR retain outcomes after updates; changed sections become pending. Baseline decisions keep their existing scope. Do not migrate decisions between main and a PR by path/hash inference. Draft PRs can be inspected/reviewed; closed or merged PR revisions are historical and read-only. Revalidate source eligibility on write, based on the latest successfully observed lifecycle.

## Risks / Trade-offs

- Polling is eventually consistent: closure or new commits can take until the next successful run to appear. UI labels last synchronization rather than claiming live GitHub state.
- Large repositories or inaccessible fork heads can prevent a complete generation; preserve saved data and show the reason instead of dropping entries.
- Rate limits and finite job budgets can delay discovery beyond one interval. Persist progress between project sweeps and expose last attempt/success to make delays observable.
- PR permission changes require operators to update installation grants; credentials remain deployment-managed and redacted.
- Persisted revisions increase storage; retention/purging is a separate decision.

## Migration Plan

1. Review proposed sp-026 and sync prerequisite specs before archival; do not renumber their requirements.
2. Add timestamped PostgreSQL Liquibase changesets for PR provenance/revisions/files/sync state/cursor and audit tables. Add a nullable source discriminator/PR scope to existing decision anchors; existing decisions remain baseline-scoped. No destructive migration.
3. Deploy backend contracts and generated clients, then UI. No new dependency or lock table is needed. Update GitHub App read permissions and installation approvals before enabling successful discovery.
4. Initial scheduled/manual discovery populates open PRs; it does not backfill old closed PRs.
5. Roll back application behavior with scheduling disabled if needed; retain additive tables/history and existing baseline data. Any later schema removal follows sp-021.

## Verification Plan

Map every delta scenario to named tests in verification.md during implementation. HTTP scenarios require operation-named `src/itest` classes using named request helpers and WireMock GitHub fixtures; scheduler/locking scenarios require PostgreSQL-backed competing-instance tests with a controllable clock, not fifteen-minute sleeps. Frontend tests cover source mixing, limits, errors and scope changes. Run OpenSpec validation, spec lint, `./gradlew check integrationTest`, and frontend test/build before completion.

## Open Questions

None blocking proposal review. Eight-minute per-binding and twelve-minute dispatcher budgets are explicit initial limits; verify practical adequacy with integration fixtures before implementation is considered complete.

## References

- [GitHub pull-request REST API](https://docs.github.com/en/rest/pulls/pulls): permission requirements, head metadata, pagination and changed-file limits.
- [ShedLock documentation](https://github.com/lukas-krecan/ShedLock): JDBC database time, skipped lock contention, and the requirement to keep execution shorter than lockAtMostFor.

## Overview presentation simplification

User-approved refinement: remove the overview subtitle, repository/snapshot diagnostic block and PR sync status text. Keep saved content and source details in content views; retain one concise retryable warning when refresh fails. No API or synchronization changes.

## Scheduled discovery failure diagnosis

Local integration tests previously shared the development public schema, leaving hundreds of fake repository bindings for the real scheduler. Isolate tests in their own schema. Apply the existing 30-second GitHub blob time limit to every GitHub operation so PR enumeration does not inherit a one-second default. Preserve overall work budgets and last successful data. Include binding/repository and exception type in scheduled warnings without logging credentials or arbitrary exception messages.
