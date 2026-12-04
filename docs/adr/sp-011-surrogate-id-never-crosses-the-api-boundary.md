# ADR sp-011: The surrogate primary key never crosses the API boundary, enforced by an ArchUnit rule

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-13

Technical Story: every entity here carries two identities — a surrogate `id` (a `SEQUENCE` value, see `AbstractCreateEntity`) used only to join rows, and a server-minted
`internalRef` (see
`GeneratedInternalRef` / `InternalReferenceGenerator`) used by APIs, events, and other domains. The contract honours that split today: every path is `/{projectRef}`,
`/{reviewRef}`, or `/{changeRef}`, and no response schema declares an `id` property. Nothing enforces it. A single `id:` added to a schema, or one `/{id}` path, would publish a
sequence value as a de-facto public contract — after which it can never be renumbered, the id strategy can never change, and other domains will have stored it as a foreign key.

## Context and Problem Statement

The surrogate key is an implementation detail of this service's storage. Once it appears in a URL, a response body, an error detail, an event payload, a `Location` header, an
`ETag`, or a pagination cursor, it stops being one: consumers link by it, and the service loses the freedom to renumber, to re-shard, or to switch `SEQUENCE` for anything else. It
is also a weaker identifier than the ref — guessable and dense, so an id in a path invites enumeration where an opaque ref does not.

The property is currently maintained by review, and review is exactly what fails on the third similar-looking pull request. How does this repo make the split mechanical, without
inventing new build machinery for a single rule?

## Decision Drivers

* The check must run in the standard gate (`./gradlew build`), like every other architectural rule in this repo — not as a separate tool someone has to remember.
* It must cover both halves of the leak: a schema *property* named `id`, and a path or query *parameter* named `id`.
* No new dependency and no new file format. `forbiddenApis` cannot express it (its signature files match classes and methods, not property names), and a YAML linter would be a
  second parser for an artefact the build already parses.
* The rule must be provably non-vacuous: a rule that passes because it matched nothing is worse than no rule, because it reads as coverage.

## Considered Options

* An ArchUnit rule over the generated types (chosen)
* A test that parses `specmorrow-api.yaml` directly
* A `pre-commit` grep over the contract, in the shape of sp-010's spec lint
* Status quo: review-only

## Decision Outcome

Chosen option: **an ArchUnit rule over the generated types**, because the generated types *are* the contract in compiled form — `openApiGenerate` runs before `compileJava`, so
checking the classes checks the YAML, one build step later and in the language this repo's other mechanical rules already speak.

1. No field in `com.specmorrow.dto..` SHALL be named `id`, nor be serialised as `id` via
   `@JsonProperty("id")`. A schema property named `id` becomes exactly such a field, so this covers request bodies, response bodies, and nested schemas alike.
2. No method in `com.specmorrow..` SHALL bind a `@PathVariable` or `@RequestParam` named `id`, however the name is spelled (`value` or `name`). A path parameter named `id` becomes
   exactly such a binding on a generated `com.specmorrow.api` interface method.
3. Both parts SHALL live in `ArchUnitTest` as one rule, `NO_SURROGATE_ID_ON_THE_API_BOUNDARY`, so they run in `./gradlew archUnitTest` as part of `./gradlew build`.
4. The rule SHALL be verified non-vacuous when it is written or changed, by temporarily pointing it at a name that *does* exist and confirming it fails. Recorded here because the
   check is invisible afterwards: pointing it at `cprn` flagged 2 DTO fields, and at `ref` flagged 36 parameter bindings — so both halves match real code and would catch a real
   violation.
5. Existing code needs no migration: the repository satisfies the rule as written on the day it is added. This ADR is a ratchet, not a cleanup.

The surrogate key's *other* escape routes — an id inside a pagination cursor, an `ETag`, or an error detail — are not mechanically checked, because they are values rather than
declarations and would need a runtime assertion per endpoint. They remain review items, stated here so the rule's edge is explicit rather than assumed.

### Positive Consequences

* The convention holds against a schema edit by anyone, or by any agent, without a reviewer noticing.
* Zero new tooling: one rule in a file that already holds nine.
* The failure message names the offending field or method, so the fix is obvious from CI output.

### Negative Consequences

* Indirect: the rule reads as a rule about Java types, and a newcomer editing the YAML has to learn that the check lives one artefact downstream. Mitigated by the javadoc on the
  rule and by this ADR.
* Blind to value-level leaks (cursors, `ETag`s, error details) — see above.
* A generated type outside `com.specmorrow.dto..` (a future generator or a change to
  `modelPackage`) would fall outside part 1's predicate. `allowEmptyShould(true)` keeps the rule from failing on an empty match, which means such a move would silently reduce
  coverage rather than break the build.

## Pros and Cons of the Options

### An ArchUnit rule over the generated types (chosen)

* Good, because it runs in the existing gate with no new machinery.
* Good, because it catches both the schema half and the parameter half with one mechanism.
* Bad, because it checks a projection of the contract rather than the contract itself.

### A test that parses the OpenAPI YAML directly

* Good, because it checks the artefact under review, so the failure points at the line someone edited.
* Good, because it would also catch schemas that never reach a generated type.
* Bad, because it needs its own YAML traversal (paths, parameters, `components.schemas`, `allOf`
  composition, `$ref` following) — considerably more code than the rule it enforces, and a second parser to keep correct as the contract grows.

### A `pre-commit` grep, as in sp-010

* Good, because it fires before the commit rather than in CI.
* Bad, because a grep for `id:` cannot tell a schema property from a description mentioning "id", and `$ref` composition means the property may not be textually near the path that
  exposes it.
* Bad, because it would live outside the build, so a push that skipped hooks reaches CI unchecked.

### Status quo: review-only

* Good, because it is free and currently holds.
* Bad, because "currently holds" is the state every convention is in right up to the commit that breaks it, and this one cannot be undone once consumers have stored the value.

## Links

* Enforces the identity split introduced by `GeneratedInternalRef` / `AbstractCreateEntity`
  (`openspec/changes/internal-reference-generation`, design.md Decision 1) and specified in
  `openspec/specs/service-internal-reference/spec.md`.
* Same enforcement philosophy as [sp-010](sp-010-spec-convention-lint.md): a convention that matters gets a mechanical check, and the check lives wherever it is cheapest to run —
  pre-commit there, the build gate here.
