# ADR sp-031: Baseline requirements carry decisions, and imports read spec history on demand

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-19

Technical Story: OpenSpec change `review-baseline-requirements`. Reviewers approve the baseline specification itself, and the external review tool's decisions on it must be importable, including decisions made on earlier wording.

## Context and Problem Statement

Decisions exist only for requirements in active changes (SP-RV-0002). Of 1681 records exported from the external review tool, 1622 decide baseline requirements, and 1238 of those were made on wording that has since changed. Matching a decision to its earlier wording means reading earlier versions of a spec file. sp-028 keeps Git history reads off the request path and limits them to syncs. Where may baseline decisions live, and when may history be read?

## Decision Drivers

* One decision model and one audit trail for change and baseline requirements.
* Imported decisions on earlier wording must stay truthful: shown as history, never as the current outcome.
* Request latency and cache load must stay bounded.
* No new transport, fetch or credential path (sp-029).

## Considered Options

* A separate table and API for baseline decisions.
* Baseline decisions in `requirement_decision`, with earlier wording matched at sync time and stored with the snapshot.
* Baseline decisions in `requirement_decision`, with earlier wording matched during an import, through bounded reads of the existing cache.

## Decision Outcome

Chosen option: "Baseline decisions in `requirement_decision`, with earlier wording matched during an import, through bounded reads of the existing cache". It reuses the decision model unchanged and reads history only for the rare administrator import that needs it.

* Requirements of `specs/**/spec.md` in a default-branch snapshot SHALL accept decisions under the same rules as change requirements (SP-RV-0024). Their decisions SHALL be ordinary `requirement_decision` rows: `path` under `specs/` and no PR. They SHALL NOT be recorded on PR sources.
* Baseline reads SHALL use the existing summary and audit-trail contracts, with `specs/<capability>` as the scope path (SP-RV-0025).
* This amends sp-028. A decision import (SP-RV-0027) MAY read earlier versions of baseline spec files on the request path, under these limits:
  * reads come from the existing Git source cache, from history reachable from the snapshot commit, with no fetch (sp-029);
  * at most 50 versions per file, 200 files and 20 seconds per request;
  * a file not read within these limits SHALL count as no match, never as a failure.
* A record matched to earlier wording SHALL be stored on that wording's content hash, so the requirement's current outcome stays pending and the audit trail marks the event as earlier content.
* History reads SHALL follow renames of the spec file (`git log --follow`), so wording from before a move of the spec root is found.
* A record whose hash matches no version SHALL be matched to the version committed at or before its decision time (SP-RV-0028). The preview SHALL report it as matched by review date, separately from hash matches.
* Syncs keep sp-028's rules unchanged.

### Positive Consequences

* The external tool's decisions on the baseline, including on earlier wording, join Specmorrow's audit trail.
* No schema change: existing decision, summary, history and thread code covers baselines.

### Negative Consequences

* A preview or import can take up to the 20-second budget for large histories.
* Records beyond the limits are reported as unverified and need the existing opt-in or a second run.
* A date match assumes the reviewer saw the committed text at that time. A commit made earlier but pushed after the review would be taken as the reviewed text.

## Links

* Amends [sp-028: Snapshots keep each archived change's prior baseline from Git history](sp-028-snapshot-prior-baselines-from-git-history.md)
* Relates to [sp-029: Acquire snapshot source and history through a private bare Git cache](sp-029-git-backed-source-acquisition.md)
* Relates to [sp-030: Administrators may import decisions attributed to members](sp-030-admin-imports-decisions-attributed-to-members.md)
