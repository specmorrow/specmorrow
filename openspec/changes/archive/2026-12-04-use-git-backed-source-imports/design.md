## Context

OpenSpecImportService currently resolves a commit, retrieves its recursive tree, and fetches recognized blobs individually through Feign. It already validates paths, UTF-8, file counts, byte limits, and content hashes. OpenSpecPriorSpecImportService retrieves historical baselines; PullRequestImportService shares source import behavior. Immutable snapshots and PR revisions are already persisted separately from reviews and decisions.

The user wants App-backed Git acquisition followed by database storage of each recognized spec, archived change, and active change file. A full working checkout is unnecessary: a bare object database provides the same committed bytes without materializing a working tree.

## Goals / Non-Goals

**Goals:** Incrementally fetch repository history; import exact revisions into the existing database model; retain reliable reads and review provenance through failures, force-pushes, disconnects, and cache loss; reuse existing validation and transactions.

**Non-Goals:** A checkout per OpenSpec change, executing repository code, arbitrary history browsing UI, Git write access, webhooks, changing polling schedules, database deduplication, or replacing Specmorrow's decision audit trail with Git history.

## Decisions

### Git acquires; the database serves

Keep a private bare repository per backend instance, scoped by configured App identity, installation ID, and immutable GitHub repository ID. Multiple projects with that exact source authorization scope can reuse it; every project still independently authorizes reads and owns its persisted snapshots. Different installations never reuse objects as evidence of permission. Scope directories using validated internal identifiers under a dedicated cache root, never caller-supplied filesystem paths.

Use native Git via argument-vector process execution, not a shell. Confirm runtime availability and pin the deployed Git package/image version under sp-022. No Java Git dependency is proposed. A normal checkout duplicates files and introduces unnecessary working-tree behavior; per-request clones discard incremental-fetch benefits. A shared network volume/cache service adds coordination without a current need.

Git storage is disposable and instance-local. Do not require a shared volume across replicas. Reuse existing database locks/publication checks for logical sync operations; serialize fetch/read/eviction within each physical cache with a filesystem lock held for the operation. Independent caches on different instances are safe; publication remains scoped to the active binding.

### Connection and synchronization

1. Existing project authorization, App JWT installation resolution, and GitHub REST verification establish current repository access, immutable identity, default branch, and desired head SHA. A warm cache never bypasses access verification on a new sync.
2. Obtain a short-lived installation token. Initialize/fetch a private bare repository into a temporary directory on first use and atomically publish it only after a successful fetch. Incrementally fetch on later syncs.
3. Fetch repository updates once per synchronization, not once per OpenSpec file. Local blob/history reads do not issue per-file GitHub requests. Continue building complete logical snapshots initially; importing only changed files is deferred because deletion, rename and full-snapshot validation semantics must remain intact. Fetch default-branch history without a shallow depth restriction. Fetch only refs needed for baseline and active PR imports; avoid an unrestricted mirror of every remote ref. For a PR, use its verified base-repository PR head ref where available, and verify the fetched commit matches the REST metadata head SHA. Do not silently substitute a merge ref or fall back to an arbitrary fork URL.
4. Resolve exact commit objects, enumerate recognized files, and read blobs at immutable SHAs. Ref movement during import must not change the selected revision. If that SHA cannot be fetched, retain the previous successful import and retry discovery later.
5. Apply existing path normalization, duplicate detection, valid UTF-8, archive classification, file limits, selected-path filtering, allow-empty behavior, deadlines, sorting, and hashing. Import regular files only; reject recognized symlink/submodule entries rather than resolving them. Do not run hooks, filters, LFS downloads, submodules, or repository executables.
6. Persist every recognized spec, active change, and archived change file with its exact content, normalized path, hash, and archive state in the existing immutable snapshot/PR revision model. Retain repository identity and commit provenance. No new table per file category is needed.
7. Validate and fetch before claiming idempotency keys; publish complete imports atomically through existing persistence services. Repeated repository/SHA imports remain idempotent. Re-check active binding before publication so disconnect/reconnect cannot publish obsolete work.
8. Existing endpoints read the database only. Git cache failure or deletion does not prevent access to saved snapshots, PR revisions, or decisions.

REST remains responsible for repository verification, token issuance, PR metadata/lifecycle, and existing scheduling/discovery. Replace only source-tree/blob and supported history acquisition. Do not maintain a second automatic REST source fallback after rollout: it doubles behavior and complicates failures. Rollback is deployment rollback, preserving database compatibility.

### History and retention

Traverse only history reachable from the selected snapshot commit. Preserve sp-028 semantics for the archive-introduction commit, its first parent, saved prior baseline reuse, and definitive unavailable results. Missing objects, fetch errors, timeouts, or truncated searches are transient failures, never definitive absence. Preserve already saved prior specs and retry missing entries later. Fetch failure for optional history must not discard a successfully acquired baseline. Do not claim that Git alone resolves rename or merge ambiguity; add representative merge, rename, root-commit, and rewritten-history fixtures before changing interpretation.

Database snapshots, prior specs, PR revisions and decision history survive cache eviction, force-push, and disconnect. An uncached historical commit may become unreachable remotely; saved review evidence remains readable, while unsaved history may be unavailable. Disconnect does not delete a cache shared by another active binding; cleanup removes only idle, unreferenced entries under the same cache lock.

### Resource and credential boundary

Supply tokens through an ephemeral noninteractive credential mechanism; never embed them in remote URLs, process arguments, persisted Git config, application data, or logs. Disable inherited credential helpers, interactive prompting, hooks, and untrusted Git configuration; restrict transports to the verified GitHub HTTPS origin and do not forward credentials to redirected/unverified hosts. Credentials must be removed on success, failure, cancellation, and timeout. Diagnose auth failures without logging subprocess secrets or repository file contents.

Define startup-validated positive limits for process duration, per-repository cache bytes, total cache bytes, and concurrent fetches. Defaults, set from the `requirements` measurements in feasibility.md with about 3x headroom: 60 s per Git fetch process, 256 MiB per cache, 2 concurrent fetches per instance, and 7 days idle retention before eviction. History keeps sp-028's 100 archives and 20 s per sync. The total cache bytes limit has no default; deployment must set it from the number of bound repositories. Bound stdout/stderr, enforce a hard fetch deadline, terminate child processes on cancellation, and enforce storage limits during fetch through an OS/filesystem quota or equivalent hard boundary. A post-fetch size check alone is insufficient. Reject an import when capacity cannot be reserved; idle eviction must never remove an in-use cache. Failed initial clones and corrupt caches are removed/rebuilt under lock. Expose safe duration, byte, and failure metrics; do not expose local paths or source content through API errors.

## ADR and specification plan

Before implementation, read accepted sp-001/003/008/012 for tests; sp-004/014/018 for service/module structure; sp-006/007/009/010/011/015 for validation, mapping, IDs and contracts; sp-013/016/017/019/020/021/022/024/025/027/028 and their applicable linked decisions for transactions, access, persistence and runtime dependencies. Existing sp-026 is proposed, not accepted; preserve its implemented PR provenance and locking behavior while its separate review remains open. Apply service-api-integration to remaining REST calls; specify Git transport resilience in this new capability rather than pretending it is Feign HTTP.

[sp-029](../../../docs/adr/sp-029-git-backed-source-acquisition.md) (accepted 2026-10-16) amends sp-025's source transport and sp-028's API-specific history acquisition, preserving their immutable storage, authorization and failure guarantees. sp-028, store-archived-prior-specs and the code all use the same history budget: 100 archived changes and 20 seconds per sync. The new technical capability is unnumbered under the existing prefix registry. No registry changes are needed.

## Risks / Trade-offs

- Large application monorepos → full reachable history can exceed time/storage limits; measure a representative monorepo as well as the requirements repository. Fail clearly within limits rather than silently using shallow history.
- Local disk and process management → require a runtime quota boundary, startup checks, cleanup, and replica-safe publication; caching reduces API source reads but is not free infrastructure.
- Cache revocation → sync always verifies current App access; retained database evidence follows existing project authorization and disconnect retention rules.
- Broad source transfer → a clone can acquire non-OpenSpec history; keep it private, bounded and disposable, and import only recognized OpenSpec files into the database.

## Migration Plan

1. Measure current REST baseline/history import against cold Git acquisition and warm fetch/local history using disposable private caches. Record duration, transferred bytes, disk use, file/hash parity, and resource-limit behavior without committing repository content or tokens.
2. Agree the ADR amendment, prerequisite-spec reconciliation, runtime Git version, quota mechanism, and numeric limits. Stop before implementation if the deployment cannot enforce the required boundaries.
3. Add Git cache transport and fixtures; reuse existing import validation and persistence, then switch baseline, history, and PR file reads together. Remove REST tree/blob/history calls only after every caller is migrated; retain methods still used for metadata.
4. Run scenario-linked tests and required backend/API checks, compare imported hashes and before-text with existing saved data, then deploy with an empty cache. Existing bindings populate caches on their next existing sync trigger; no database backfill or snapshot deletion.
5. Roll back the application version if acquisition fails operationally. Existing schema/data stay readable; remove caches only after active work stops. Sync/archive this change after its dependent specs and verification gates are complete.

## Open Questions

- Which deployed filesystem/runtime can enforce per-cache and aggregate storage quotas during native Git fetch?
- What total cache byte limit should each deployment set? A representative monorepo may exceed the 256 MiB per-cache default and must be measured.
- Can the existing hosting request/deadline budget accommodate cold clones? If not, propose asynchronous acquisition separately rather than silently changing endpoint contracts.
