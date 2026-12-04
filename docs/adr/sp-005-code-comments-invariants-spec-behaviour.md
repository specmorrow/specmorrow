# ADR sp-005: Code comments carry code-level invariants; the spec carries behaviour

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-13

Technical Story: In a spec-driven service, settle where each kind of documentation lives — behaviour in the spec, invariants in the code — so it does not have to be re-decided each
time a comment restates a spec rule or a rationale note is questioned.

## Context and Problem Statement

This service is spec-driven: behaviour is written in `openspec/specs/<capability>/spec.md` before implementation, and the spec is the source of truth for *what the system does*.
Code (services, entities) also carries Javadoc and inline comments. When those comments restate the behavioural rule, a reviewer reasonably asks "isn't this already in the spec —
why duplicate it here?"; when they are trimmed away wholesale, the code loses the one thing a reader at the call site needs — *why this line is the way it is and what breaks if you
change it*. The `RequirementAnchorService` Javadoc that triggered this is the concrete case: part of it restated the ACTIVE one-per-project rule (already in `project/spec.md`), and
part of it recorded a non-obvious code invariant — the `ACTIVE-PROJECT` HMAC prefix keeps the ACTIVE project-slot key space disjoint from the identifying-tuple hash so the two can
share the `active_marker` column without a false collision, and `projectRef` must NOT be canonicalised because it is case-sensitive everywhere else. How should we decide, without
re-litigating per comment, which documentation belongs in code and which belongs in the spec?

## Decision Drivers

* Single source of truth — a behavioural rule should be stated once, in the spec, not maintained in two places that can drift.
* Locality — the reason a specific line is safe (or dangerous to change) must be readable where that line lives, or it will not be read before someone breaks it.
* Regression prevention — the case-sensitivity / disjointness notes exist because their absence reintroduces bugs already found in review (a false `409`).
* No ceremony for trivia — obvious code needs no comment; this governs load-bearing rationale only.

## Considered Options

* Split by question answered: code comments state code-level invariants and cite the spec for behaviour; the spec owns behaviour.
* Behaviour and rationale both in the spec; code comments minimal (a one-line summary + a spec pointer, nothing more).
* Behaviour and rationale both in the code Javadoc; the spec kept thin.

## Decision Outcome

Chosen option: "Split by question answered", because it removes the duplication the reviewer objected to while keeping at the call site the invariants that prevent regressions, and
it gives a mechanical test for future comments instead of a per-case debate.

The rule:

1. **The spec answers *what the system does*.** Behavioural rules — e.g. "a project may hold at most one non-terminal ACTIVE review" — live in `openspec/specs/<capability>/spec.md`
   and are not restated in code. A comment that duplicates a behavioural sentence from the spec SHALL be trimmed to a pointer.
2. **Code comments answer *why this code is the way it is* — the invariant a maintainer must not break.** Keep a comment when its removal would let a plausible future edit
   reintroduce a bug: the `ACTIVE-PROJECT` prefix keeping the key spaces disjoint, "do NOT canonicalise `projectRef`", "reserve the idempotency key before persistence", and the
   like. These are properties of *this code*, not of the behaviour, and the spec is the wrong place for them.
3. **End a code rationale block with a spec pointer** — `see openspec/specs/<capability>/spec.md` — the way the existing `RequirementAnchorService` Javadoc already does, so a
   reader knows where the behavioural source of truth is.
4. **Trivia gets no comment.** This ADR governs load-bearing rationale; self-evident code stays uncommented (KISS).

The mechanical test for a reviewer or author: *if this comment were deleted, could someone reading only the spec still make a correct edit here?* If yes, the comment duplicates the
spec — trim it. If no — the comment holds a fact only visible at this line — keep it.

### Positive Consequences

* Behavioural rules stay single-sourced in the spec; reviewers stop finding the same rule stated in both places.
* The invariants that previously required review to catch (false-`409` collisions, `projectRef` case-sensitivity) stay documented exactly where an editor would trip over them.
* Future "spec or code?" comments have a one-line test to apply instead of a discussion.

### Negative Consequences

* The split is a judgement call at the margin — "behaviour" vs "invariant" is usually clear but not always; borderline cases still need a moment's thought.
* Existing rationale comments predate this ADR and are aligned as the files they live in are next touched, not in a sweep.

## Pros and Cons of the Options

### Split by question answered

* Good, because behaviour is single-sourced in the spec and invariants stay local to the code.
* Good, because it yields a mechanical test, ending per-comment debates.
* Bad, because the behaviour/invariant boundary is occasionally a judgement call.

### Behaviour and rationale both in the spec; code comments minimal

* Good, because there is exactly one document to read.
* Bad, because the reason a specific line is safe is then a `git`/spec hunt away from the line — so it is not read, and the invariant gets broken. The bugs this prevents were found
  precisely because the reasoning was at the call site.

### Behaviour and rationale both in code Javadoc; spec kept thin

* Good, because everything is at the call site.
* Bad, because it duplicates behavioural rules the spec owns (the exact objection raised in review) and undermines the spec-driven workflow's source of truth.

## Links

* Governs documentation placement across the service; the spec-driven workflow (`openspec/`) remains the behavioural source of truth.
  Complements [sp-001](sp-001-test-structure-conventions.md) (conventions), does not change it.
