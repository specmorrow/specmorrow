# ADR sp-007: MapStruct: every `@Mapping(ignore = true)` must state why

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-13

Technical Story: MapStruct's `unmappedTargetPolicy = ERROR` forces every target property to be mapped or explicitly ignored. `ignore = true` silences the compiler, but an ignore
with no rationale reads as "is this deliberate, or did someone forget to map it?" — and a genuinely-missed field hides behind the same annotation as an intentionally-skipped one.

## Context and Problem Statement

Mappers in this service run with `unmappedTargetPolicy = ERROR` (set on each `@Mapper`), so a new unmapped target property fails the build —
good. The escape hatch is `@Mapping(target = "x", ignore = true)`. As mappers accumulate ignores (audit columns, generated ids, framework fields like
`TraceableEvent.correlationId`, derived children populated in `@AfterMapping`), a bare `ignore = true` gives a reader no way to tell a deliberate skip from a forgotten mapping, and
no way to know whether a later refactor should now map the field. How do we keep ignores self-explanatory?

## Decision Drivers

* An ignore should record intent, so a reviewer/refactorer knows it is deliberate and why.
* A forgotten mapping must not be indistinguishable from an intentional one.
* No new tooling — a comment is enough; keep it lightweight.

## Considered Options

* Require a short comment on every `ignore = true` explaining why the target is not mapped.
* Leave ignores uncommented (status quo).
* Ban `ignore = true` entirely (force every field to be mapped or the type reshaped).

## Decision Outcome

Chosen option: "Require a short comment on every `ignore = true`", because it removes the ambiguity at near-zero cost while keeping the ignore where the reader is already looking.

Every `@Mapping(..., ignore = true)` SHALL carry a brief inline comment stating why the target is not mapped. Group related ignores under one comment when they share a reason (e.g.
"auditing columns set by the persistence layer"). The comment answers one of: the value is set elsewhere (which layer/hook), it is framework-owned, it is generated, or it is
intentionally absent from the source.

```java
// id + internalRef + auditing columns are set by JPA / the ref generator on insert
@Mapping(target = "id", ignore = true)
@Mapping(target = "internalRef", ignore = true)
@Mapping(target = "createdAt", ignore = true)
// amounts are computed and attached in convertAmounts() (@AfterMapping), not mapped 1:1
@Mapping(target = "amounts", ignore = true)
OpenSpecChange toEntity(OpenSpecChangeRequest request);
```

This applies to all MapStruct mappers in the service. A bare `ignore = true` with no rationale is a review-blocking omission, the same as an unexplained `@SuppressWarnings`.

### Consequences

* Good, because a deliberate skip and a forgotten mapping are now visually distinct.
* Good, because a later refactor can see which ignores are safe to drop (source field now exists) versus permanent (framework/generated).
* Bad, because it is a convention enforced by review, not by the compiler — a reviewer must check for it.
* Neutral: comments can drift from the code; keep them short and reason-oriented, not a restatement of the field name.

## Notes

* Not currently enforced by ArchUnit/checkstyle (a MapStruct-annotation content rule is not readily expressible). Enforced at review time; revisit if a lint becomes available.
* Complements the ArchUnit rule that every `*Mapper` is a MapStruct interface (`ArchUnitTest`) and sp-005 (comments explain invariants/why, not what).
