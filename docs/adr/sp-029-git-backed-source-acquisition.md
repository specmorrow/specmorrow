# ADR sp-029: Acquire snapshot source and history through a private bare Git cache

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-16

Technical Story: OpenSpec change `use-git-backed-source-imports` (`git-source-cache`).

## Context and Problem Statement

sp-025 rules 3 and 4 make a sync read one commit's tree and every recognized blob through the GitHub REST API with Feign. sp-028 adds per-archive history calls (`commits?path=`, `contents?ref=`). Each sync therefore issues a request per OpenSpec file and per archived change, and large repositories fill in prior baselines over several syncs. A measurement of the `requirements` repository (feasibility.md) showed a cold bare clone in 8.6 s (68.4 MiB pack), a no-op fetch in 1.4 s, all OpenSpec blob reads in under 0.1 s and history for all 71 archives in 2.4 s. How can source and history be acquired with fewer remote calls without weakening sp-025's credential, immutability and failure guarantees?

## Decision Drivers

* Keep sp-025's App-scoped read-only access, short-lived tokens, atomic immutable snapshots and last-successful-snapshot retention.
* Keep sp-028's definitive-versus-retryable distinction and its storage of prior baselines.
* Fetch once per sync instead of reading once per file or archive.
* Read endpoints never depend on Git availability.
* Bounded process, storage and credential exposure on the backend host.

## Considered Options

* Keep REST tree, blob and history reads (sp-025 and sp-028 unchanged).
* A private bare Git cache per App, installation and repository, using native Git.
* A working checkout per sync or per change.
* A Java Git library (JGit).

## Decision Outcome

Chosen option: "A private bare Git cache per App, installation and repository, using native Git", because it is the only option that removes per-file and per-archive requests while leaving the database as the only read path.

This amends sp-025 rules 3 and 4 and sp-028's acquisition rules. All other rules of both ADRs stay in force.

1. Source tree, blob and history reads SHALL come from a private bare Git repository. Its scope is the App ID, installation ID and immutable GitHub repository ID, on each backend instance. Caches of different installations SHALL NOT share objects. Cache directories SHALL be derived from validated internal identifiers, never from caller input.
2. REST through Feign (sp-025 rule 3) SHALL remain the transport for installation tokens, installation and repository verification, default branch and head SHA, and PR metadata and lifecycle. Every new sync SHALL verify current access through REST before it uses the cache, even when the cache is warm.
3. A sync SHALL fetch once, without shallow depth, and only the refs it needs: the default branch, and verified base-repository PR head refs. It SHALL then read the exact resolved commit. A fetched PR head that differs from the REST metadata SHA SHALL NOT be imported.
4. Git SHALL run as a native process with an argument vector, not through a shell. The Git version SHALL be pinned in the runtime image (sp-022). Hooks, filters, LFS, submodules, credential helpers, interactive prompts and inherited configuration SHALL be disabled. Only the verified `https://github.com` origin is allowed.
5. The installation token SHALL be supplied through an ephemeral, noninteractive mechanism. It SHALL NOT appear in remote URLs, process arguments, persisted Git configuration, application data or logs. It SHALL be removed on success, failure, timeout and cancellation.
6. Recognized files SHALL pass the existing sp-025 validation and be stored exactly as today. Recognized entries that are symlinks or submodules SHALL fail the import.
7. Prior baselines (sp-028) SHALL be derived from history reachable from the selected commit. The derivation uses the commit that introduced the archive folder and that commit's first parent. Definitive and retryable results keep sp-028's meaning, and a missing object, fetch failure or timeout is retryable. The budget of 100 archives and 20 seconds per sync stays.
8. The cache is disposable. Every limit is configurable, positive and validated at startup. Defaults: 60 s per fetch process, 256 MiB per cache, 2 concurrent fetches per instance, and eviction after 7 idle days. Each deployment SHALL set a total cache limit. Storage limits SHALL be enforced during fetch, not only checked afterwards. A failed first clone SHALL NOT be published. Fetch, read and eviction SHALL be serialized per cache, and an in-use cache SHALL NOT be evicted.
9. There is no automatic fallback to REST source reads. Rollback means deploying the previous application version. The schema and data are unchanged.

### Positive Consequences

* One fetch per sync replaces per-file blob reads and per-archive history calls.
* Prior baselines for large repositories can be filled in within one sync instead of several.
* Saved snapshots, prior specs, PR revisions and decisions stay readable after the cache is lost, after a force-push, and after disconnect.

### Negative Consequences

* The runtime image must ship a pinned Git, and the host must provide private storage with a hard quota.
* A clone transfers the full repository history, including content outside OpenSpec. A large monorepo may exceed the 256 MiB default.
* Cold clones add latency to the first sync on each instance.
* Git transport resilience is specified by this ADR and `git-source-cache`. The Feign resilience policy does not cover it.

## Pros and Cons of the Options

### Keep REST tree, blob and history reads

* Good, because it needs no new runtime dependency or local storage.
* Bad, because the request count grows with the number of files and archives, and history fills in over several syncs.

### A working checkout per sync or per change

* Bad, because it duplicates files and adds working-tree behaviour.
* Bad, because a fresh clone per sync loses incremental fetch.

### A Java Git library (JGit)

* Good, because it avoids managing external processes.
* Bad, because it adds a dependency and its own transport and credential handling, which still need equivalent hardening.

## Links

* Refined by [sp-035](sp-035-approve-specs-before-implementation.md) (token scope)
* Amends [sp-025: GitHub App connections and immutable project source snapshots](sp-025-github-app-project-source-snapshots.md) rules 3 and 4
* Amends [sp-028: Snapshots keep each archived change's prior baseline from Git history](sp-028-snapshot-prior-baselines-from-git-history.md) acquisition rules
* Relates to [sp-022: Full version pinning](sp-022-full-version-pinning.md)
* Relates to [sp-013: Idempotency claim and content verification](sp-013-idempotency-key-content-verification.md)
* [git-source-cache change spec](../../openspec/changes/use-git-backed-source-imports/specs/git-source-cache/spec.md)
