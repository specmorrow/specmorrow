# ADR sp-038: Requirements state business behaviour, not the API

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-12-04

## Context and Problem Statement

A requirement can easily read as an API description: "a member calls `GET /projects/{projectRef}` and gets a 200". The path, verb, status codes, claim names and class names
are already fixed by the OpenAPI contract (sp-015) and by the endpoint tests, so the requirement repeats them without adding anything, and a reader who wants the business rule
reads past them. A requirement worded around the API also has to change whenever the contract does, even when the rule stays the same. How do requirements stay readable as
business rules while the technical detail stays exact?

## Decision Drivers

* A reviewer, including one who does not read code, understands a requirement from its title and text alone.
* Technical detail has one home: the OpenAPI contract and the tests.
* The rule is checked by the existing spec lint (sp-010), not left to review.

## Considered Options

* Requirements state business behaviour; the API detail stays in the contract and the tests.
* Requirements state the API exactly, as a second copy of the contract.
* No rule; each author decides.

## Decision Outcome

Chosen option: "Requirements state business behaviour", because it keeps each requirement readable as a rule and leaves the exact detail where it is already verified.

1. A requirement's title, text and scenario steps SHALL say what the system does and what the outcome is, in plain words.
2. They SHALL NOT contain an HTTP verb, URL path, status code, header name, claim name, class name or operation name. Write "an administrator creates a project", not "posts to
   /projects"; "is refused", not "gets a 403"; "the administrator role", not `ADMIN`.
3. The exact technical detail stays in the OpenAPI contract and in the tests. A scenario MAY name an exact value once, in the step that needs it, when the test depends on it.
4. A cross-reference to another requirement SHALL say what that rule is in words, not only its ID (sp-009).
5. The rule applies to every requirement a change adds or modifies. Existing requirements are not reworded only to satisfy it.
6. Enforcement: `scripts/check-spec-conventions.sh` (sp-010) fails when a requirement title under `## ADDED Requirements` or `## MODIFIED Requirements` of an active change
   (`openspec/changes/<name>/specs/`, not `archive/`) holds an HTTP verb followed by a path, or a status code (a three-digit number after a word such as status, returns or gets,
   or in inline code). Text and scenario steps, and the other terms of rule 2, are checked in review.

### Positive Consequences

* Requirements read as business rules, and a contract change that keeps the rule leaves the requirement untouched.
* The lint catches the most common slip, an endpoint or status code in a title, before review.

### Negative Consequences

* The lint checks titles only; wording in text and scenarios depends on review.
* A business quantity that is a three-digit number after a word such as "returns" can trip the lint and has to be reworded.

## Pros and Cons of the Options

### Requirements state business behaviour

* Good, because a requirement survives contract changes that do not change the rule.
* Good, because the detail is stated once, where a test verifies it.
* Bad, because a reader who wants the endpoint has to open the contract.

### Requirements state the API exactly

* Good, because the requirement names the endpoint directly.
* Bad, because it duplicates the contract, and the two drift.

### No rule

* Good, because nothing needs enforcing.
* Bad, because requirements keep mixing business rules and API detail.

## Links

* Extends [sp-009](sp-009-requirement-id-numbering.md) and [sp-010](sp-010-spec-convention-lint.md).
* Relies on [sp-015](sp-015-openapi-source-of-truth.md) for the API detail.
