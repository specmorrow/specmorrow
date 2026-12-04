# ADR sp-030: Administrators may import decisions attributed to members

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-19

Technical Story: OpenSpec change `import-external-review-decisions`. Reviewers already recorded decisions in an external review tool, and those decisions belong in Specmorrow's audit trail.

## Context and Problem Statement

sp-027 says a requirement decision can only be recorded by the project's owner or an active member, and it is attributed to that caller. An import writes many decisions made by other people, so no single caller made them. Who may import them, and whom are they attributed to?

## Decision Drivers

* Every decision in the audit trail must still come from someone on the project (sp-027).
* The importing person must not appear as the decider of decisions they did not make.
* Mapping external names to accounts is a trust decision and must be explicit.

## Considered Options

* Each member imports their own decisions.
* An administrator imports, and each decision is attributed to the importing administrator.
* An administrator imports, and each decision is attributed to a mapped active member.

## Decision Outcome

Chosen option: "An administrator imports, and each decision is attributed to a mapped active member". It is the only option that keeps attribution truthful and still lets one person run the import.

* Only a caller with the `ADMIN` role SHALL preview or commit a decision import (`SP-RV-0017`, `SP-RV-0020`).
* Each imported decision SHALL be attributed to the account that an administrator explicitly mapped for its external reviewer name. That account SHALL be the owner or an active member when the import is committed, never the importing administrator by default.
* Imported decisions SHALL record their source, the external reviewer name and the original decision time, and the workspace SHALL label them as imported (`SP-RV-0022`, `SP-RV-0023`).
* Every other decision keeps sp-027's rule: only the owner or an active member records it, as themselves.

### Positive Consequences

* Decisions made outside Specmorrow join the same audit trail and progress figures.
* Readers can tell imported decisions apart and trace each one to its external name.

### Negative Consequences

* A wrong mapping attributes decisions to the wrong person. Mappings are therefore explicit, audited and listed in every preview.

## Links

* Amends [sp-027: The ADMIN role grants access to and management of every project](sp-027-admin-role-grants-project-access.md)
* Relates to [sp-019: API access and external identifier handling](sp-019-api-access-and-identifiers.md)
