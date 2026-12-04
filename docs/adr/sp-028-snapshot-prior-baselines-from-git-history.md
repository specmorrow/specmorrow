# ADR sp-028: Snapshots keep each archived change's prior baseline from Git history

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-16

Technical Story: OpenSpec change `store-archived-prior-specs` (`SP-O-0008`, `SP-RV-0006`).

## Context and Problem Statement

An archived change's comparison needs the requirement text it replaced. The current baseline already contains the change, and reconstruction from earlier archived changes fails whenever a requirement entered `specs/` directly. In the connected `requirements` repository that is 112 of 141 archived MODIFIED/REMOVED deltas. sp-025 rule 4 limits a snapshot to one commit's tree and blobs. How can a snapshot provide real "before" text without breaking its immutability and failure guarantees?

## Decision Drivers

* Real prior text, not guesses.
* Bounded GitHub cost, and no sync that fails because of history.
* Keep sp-025's atomic, immutable snapshot and its read-only App access.

## Considered Options

* Keep client-side reconstruction only.
* Read prior baselines from Git history at sync time and store them with the snapshot.
* Read history on demand when a member opens an archived comparison.

## Decision Outcome

Chosen option: "Read prior baselines from Git history at sync time and store them with the snapshot". It is the only option that yields real text. It keeps reads off the request path, and it fits sp-025's validate-then-persist flow.

* This amends sp-025 rule 4. Besides the head commit's tree and blobs, a sync MAY read, per archived change whose delta specs modify, remove or rename requirements:
  * the commits that touched its archive folder (`GET /repos/{owner}/{repository}/commits?path=`);
  * the first parent of the oldest such commit;
  * the changed capabilities' baseline specs and the archive folder at that parent, through the contents API (`GET /repos/{owner}/{repository}/contents/{path}?ref=`). This avoids reading the parent's whole tree.
* These reads SHALL mint one installation token per sync and use the same Feign client, retry, concurrency limit and rate-limit handling as the snapshot import (sp-025 rule 3). Each new Feign method SHALL get a time-limiter entry.
* Results SHALL be stored immutably with the snapshot in `openspec_snapshot_prior_spec`. They SHALL be read before the idempotency claim and committed in the same transaction as the snapshot (sp-025 rules 5 and 6).
* Only definitive results SHALL be stored:
  * content found at the parent;
  * unavailable, when there is no commit, no parent, the file was absent, or the folder already existed at the parent (rewritten history).
  * A failed or rate-limited read SHALL store nothing, SHALL NOT fail the sync, and the next sync SHALL retry it.
* Results already stored for the same project and repository SHALL be reused; archived folders are treated as immutable.
* A sync SHALL read history for at most 100 archived changes and for at most 20 seconds; the rest SHALL wait for later syncs.
* Prior baselines SHALL be read through a project-scoped endpoint per snapshot and archived change, with the same access rules as snapshot reads (sp-019, sp-025 rule 7).
* Amendment 2026-10-20 (SP-RV-0050): a sync SHALL also store each baseline spec file as committed by the oldest commit touching it, following renames, as a row with the reserved archive key `:initial`, which no archive folder name can take. These rows follow the rules above for storage, definitive results, reuse and the 20-second budget, and open each requirement's version timeline.

### Positive Consequences

* Archived comparisons show the real requirement text that a change replaced.
* GitHub cost is paid once per archived change.

### Negative Consequences

* Storage grows by roughly one baseline spec per changed capability per archived change per snapshot. Deduplication stays future work, as sp-025 already notes.
* Folder renames and force-pushed history yield "unavailable"; the comparison then falls back to reconstruction.

## Links

* Amended by [sp-029: Acquire snapshot source and history through a private bare Git cache](sp-029-git-backed-source-acquisition.md)
* Amends [sp-025: GitHub App connections and immutable project source snapshots](sp-025-github-app-project-source-snapshots.md)
* Relates to [sp-019: API access and external identifier handling](sp-019-api-access-and-identifiers.md)
