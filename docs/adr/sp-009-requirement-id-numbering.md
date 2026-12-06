# ADR sp-009: Requirement IDs: stable per-module prefixed identifiers on openspec requirements

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-13

Technical Story: Requirements in `openspec/specs/*/spec.md` are currently identified only by their prose title (`### Requirement: <title>`), which is not stable — retitling a
requirement during a spec sync changes its identifier. RFPs, contracts, and cross-team questionnaires need to reference individual requirements by a short, permanent code (e.g.
"confirm SP-P-0003 is met"), and code/tests currently have no cheap way to point back at the spec requirement they implement.

## Context and Problem Statement

Every domain capability (`project`, `openspec`, `review`, `comment`, `activity`, ...) is specced as a list of `### Requirement: <title>` sections in
`openspec/specs/<capability>/spec.md`. Titles are free text, chosen for readability, and change during ordinary spec editing (`opsx:sync`, `opsx:archive`). There is no identifier
that stays constant across a rename, and nothing short enough to type into an RFP answer, a Jira ticket, a code comment, or a test name. How should each requirement get a stable,
referenceable ID, and where does that ID live?

## Decision Drivers

* Stability — the ID must survive a requirement being reworded, reordered, or moved between delta and main spec during `opsx:sync`/`opsx:archive`.
* Traceable both ways — from an RFP/contract question to the exact requirement, and from a requirement to the code/tests that implement it.
* Cheap to assign — authoring a new requirement should not require a central registry lookup or a build step.
* Must not break existing openspec tooling, which matches delta-spec requirements against main-spec requirements by their `### Requirement: <title>` heading text.
* One scheme, applied consistently across every capability, not decided per module.

## Considered Options

* **Embed the ID directly in the requirement heading text** (`### Requirement: \`SP-RV-0001\` A review decision remains anchored to an imported requirement`), assigned append-only
  per capability.
* Per-module prefixed sequential ID as a separate line under (or above) the heading (`<PREFIX>-NNNN` on its own line, title unchanged).
* One global sequential ID across all capabilities (`SP-0001`, `SP-0002`, ...), no per-module prefix.
* No formal ID — reference requirements by capability + title (status quo).

## Decision Outcome

Chosen option: "Embed the ID directly in the requirement heading text", because a single-line heading is what every `### Requirement:` in this codebase already looks like — one
more line per requirement to add or forget is a real cost across 100+ requirements, whereas an inline, backtick-fenced ID reads naturally as part of the heading and keeps every
requirement's ID, in every table of contents / IDE outline / `grep '### Requirement:'` scan, visible without opening the file body. The per-module prefix keeps IDs short and
immediately tells the reader which capability they belong to — exactly the shape needed for an RFP answer ("SP-RV-0004: yes, enforced by a unique constraint").

### Format

`<PREFIX>-NNNN`

* `<PREFIX>` — the capability's prefix from the registry below. Always `SP-<code>`: the fixed service prefix `SP` (specmorrow) plus a 1–3 letter capability code, e.g.
  `SP-RV`. The registry's "Prefix" column and `openspec/spec-prefixes.conf` both hold this whole string (`SP-RV`, not `RV`), and it is what the lint matches. Fixed once assigned;
  never reused for a different capability even if the capability is renamed.
* `NNNN` — 4-digit, zero-padded, sequential within that prefix, assigned in the order requirements are added to that capability's spec. Append-only: a removed requirement's number
  is never reused, and a requirement's number never changes once assigned, even if it moves position within the file.

### Placement

Inline in the `### Requirement:` heading, immediately after the literal "Requirement:" and before the title, wrapped in backticks:

```markdown
### Requirement: `SP-RV-0001` A review requirement has a stable decision identifier

The system SHALL support a stable identifier for each requirement decision in a review, so decisions and discussions remain anchored when a change is synchronized.
```

This does change the exact heading text `opsx:sync`/`opsx:archive` match between delta and main specs (see Negative Consequences) — a rename of the title must carry the ID
substring along with it — but it keeps every requirement to one line, matching the shape every existing `### Requirement:` heading already has. Scenarios under a requirement are
not separately numbered; they are addressed as "SP-RV-0001, scenario: Requirement is approved by a reviewer" when that granularity is needed.

### Registry (capability → prefix)

| Capability (`openspec/specs/<dir>`)                                                                                                                                                    | Prefix  | Notes                                                                                                   |
|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|---------|---------------------------------------------------------------------------------------------------------|
| `project`                                                                                                                                                                              | `SP-P`  | project creation and repository connection                                                              |
| `openspec`                                                                                                                                                                             | `SP-O`  | OpenSpec change import and validation                                                                   |
| `review`                                                                                                                                                                               | `SP-RV` | review decisions and requirement status                                                                 |
| `comment`                                                                                                                                                                              | `SP-C`  | comments attached to requirements and reviews                                                           |
| `activity`                                                                                                                                                                             | `SP-AC` | review and synchronization activity                                                                     |
| `validation`                                                                                                                                                                           | `SP-V`  | validation results for imported OpenSpec changes                                                        |
| `account`                                                                                                                                                                              | `SP-UA` | Keycloak-backed account administration                                                                    |
| `spec-knowledge`                                                                                                                                                                       | `SP-K`  | requirement index, conflict checks and MCP tools                                                          |
| `service-internal-reference`                                                                                                                                                           | —       | technical/cross-cutting reference-format spec, not a business requirement surface; not numbered         |
| `service-list-filter-parameters`                                                                                                                                                       | —       | technical/cross-cutting API-shape convention, not a business requirement surface; not numbered          |
| `service-local-dev-environment`                                                                                                                                                        | —       | infra/tooling spec, not a business requirement surface; not numbered                                    |
| `service-api-integration`, `service-keycloak`, `service-authorization`, `service-caching`, `service-error-handling`, `service-openapi-contract`, `service-pagination`, `service-persistence`, `service-scheduling` | —       | cross-cutting service/infra specs, not RFP-facing business requirements; not numbered under this scheme |

A new business-capability spec gets its prefix assigned in the PR/change that introduces it (added to this table in the same change), following the existing 1–3 letter,
no-collision pattern above.

### Rollout

New and modified requirements SHALL get an ID as part of the `opsx:propose`/`opsx:sync` change that adds or edits them — no separate backfill task blocks unrelated work. Existing
requirements in numbered capabilities are backfilled opportunistically (next time that spec file is touched by an unrelated change), not as a dedicated migration, since there is no
forcing function requiring day-one completeness and a stale ID is worse than a temporarily-missing one.

### Positive Consequences

* Short, memorable codes for RFPs and contracts ("SP-RV-0004") instead of quoting a full requirement title.
* Stable across spec edits — renaming a requirement's title doesn't renumber or orphan its ID.
* No collision with existing `opsx:*` sync/archive matching, which keys off the heading text, unchanged by this scheme.
* Code and tests can cite the ID in a comment (`// SP-RV-0012: idempotent on duplicate reviewRef`) without needing a central lookup service — the ID is visible directly in the spec
  file next to the requirement it names.

### Negative Consequences

* Changes the exact `### Requirement: <title>` heading text that `opsx:sync`/`opsx:archive` match between delta and main specs — retitling a requirement now also means carrying its
  embedded ID substring along correctly, which is one more thing to get right during a sync than if the ID lived on a separate, untouched line.
* IDs are assigned by convention, not enforced by a test today — a reviewer must catch a missing or duplicate ID in review until/unless a lint step is added later (explicitly out
  of scope for this ADR; a future ADR can add an `ArchUnitTest`-style or a markdown-lint check if drift becomes a real problem).
* The registry table in this ADR is the one place prefixes are declared; it must be updated in the same change that adds a new capability, or a new spec could pick a colliding
  prefix.

## Pros and Cons of the Options

### Embed the ID in the heading text (chosen)

* Good, because the ID and title live in exactly one place — no second line to add or forget per requirement.
* Good, because it matches the one-line-heading shape every `### Requirement:` in this codebase already has, and stays visible in a `grep '### Requirement:'` scan or IDE outline.
* Good, because the prefix gives immediate capability context in a short code.
* Bad, because it changes the exact heading text that `opsx:sync`/`opsx:archive` match between delta and main specs — retitling now also means carefully preserving the embedded ID
  substring.

### Per-module prefixed sequential ID as a separate line

* Good, because it's stable under retitling and doesn't interact with existing title-based delta/main matching.
* Good, because the prefix gives immediate capability context in a short code.
* Bad, because it's a second line to add per requirement, and nothing enforces it yet.

### One global sequential ID, no per-module prefix

* Good, because assignment is a single counter, not a per-module lookup.
* Bad, because a bare number carries no information about which capability it belongs to — an RFP answer citing "SP-0142" tells the reader nothing until they look it up, whereas
  "SP-RV-0004" is self-describing.
* Bad, because every module funnels through one shared counter, which is an unnecessary coordination point across otherwise-independent capability specs.

### No formal ID (status quo)

* Good, because it's zero effort today.
* Bad, because it's the exact gap this ADR closes: nothing short and stable to put in an RFP answer, and no anchor for code/tests to reference back to the spec.

## Links

* Applies to every `### Requirement:` heading in `openspec/specs/<capability>/spec.md`; does not change the OpenSpec change/delta workflow (`opsx:propose`, `opsx:sync`,
  `opsx:archive`) itself.
* Complements the repository's service-structure decisions in spirit — both are "one documented axis every module follows", here for requirement identity rather than service
  decomposition.
