# ADR sp-033: Administrators may carry imported decisions forward to current baseline text

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-19

Technical Story: OpenSpec change `carry-forward-imported-decisions`. The team treats the external review export as the current record of the baseline review, but most of its decisions were made on wording that has changed since.

## Context and Problem Statement

sp-031 stores a decision made on earlier wording on that wording's content hash, so the requirement stays pending. That keeps every decision tied to the exact text it judged (SP-RV-0002). After an import, most of the baseline therefore shows as undecided, although the review export says every requirement was reviewed. May an imported decision become the current outcome of text the reviewer did not see?

## Decision Drivers

* The current outcome must say truthfully what was reviewed.
* The baseline review state must reflect the review the team actually did.
* No second decision model, and no double counting in analytics.

## Considered Options

* Keep sp-031: decisions on earlier wording stay history only.
* Always make the newest imported decision current.
* Carry forward the newest decision per requirement only on an explicit administrator switch, marking each carried-forward decision.

## Decision Outcome

Chosen option: "Carry forward the newest decision per requirement only on an explicit administrator switch, marking each carried-forward decision". It reflects the team's review while keeping the exception visible.

* This amends sp-031. A decision import MAY set `carryForward`. With it, the newest `MATCHED` or `HISTORICAL` record per requirement ID, if `HISTORICAL`, SHALL be stored on the requirement's current content hash and become its current outcome (SP-RV-0032).
* A carried-forward decision SHALL keep the hash of the text that was reviewed (`carried_from_hash`). Every read SHALL mark it as carried forward, and the workspace SHALL label it (SP-RV-0033).
* Decisions recorded in Specmorrow, and imports with an equal or later original time, on the current text SHALL still win.
* Without the switch, sp-031 applies unchanged.
* Amended 2026-10-19 (change `carry-forward-already-imported-decisions`, SP-RV-0034): a record imported before on text other than the current text SHALL also take part in that choice. When it is newest, the import SHALL write one copy of the imported decision on the current text, with `carried_from_hash` set to the imported decision's hash and the import key `<key>|carried`, so a second run writes nothing. The imported decision SHALL stay unchanged, and no second change-request thread SHALL open.

### Positive Consequences

* After one administrator run, the baseline shows the review outcome the team relies on.
* Every carried-forward decision can be found and is labelled, so reviewers can re-check it.

### Negative Consequences

* A carried-forward approval approves text its reviewer did not read. The label and the audit trail are the only safeguards.
* Rows cannot be undone, only overridden by a new decision.
* A decision carried forward after an earlier import shows twice in Activity: as the imported event on earlier text and as its current copy.

## Links

* Amends [sp-031: Baseline requirements carry decisions, and imports read spec history on demand](sp-031-baseline-decisions-and-import-history-reads.md)
* Relates to [sp-030: Administrators may import decisions attributed to members](sp-030-admin-imports-decisions-attributed-to-members.md)
