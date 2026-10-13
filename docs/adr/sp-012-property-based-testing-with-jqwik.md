# ADR sp-012: Property-based tests use jqwik, replacing the unused easy-random dependency

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-13

Technical Story: `ContentFingerprint` and `UserKeyGenerator` both exist to make an encoding collision-free — a fingerprint collision is a spurious duplicate rejection (a legitimate
review or project operation refused for the whole look-back window), a cache-key collision is one caller's page served to another. Both were covered only by hand-picked examples,
which test the collisions someone already thought of. Separately, `org.jeasy:easy-random-core` had been a test dependency since the scaffold and was referenced by no test in the
repository.

## Context and Problem Statement

An encoding whose entire purpose is injectivity cannot be validated by examples: the examples are the cases already understood, and the failure mode is the case nobody wrote down.
What is needed is generated input, and a way to state the invariant once rather than per case.

At the same time the project carried a generator library it did not use. Adding a second one while the first sat idle would be two unused-or-overlapping dependencies where the
codebase needs one used one.

## Decision Drivers

* A library is adopted for pressure that exists, not speculative future need. The pressure here is concrete — two encodings whose correctness is a property, not a list.
* Dependency count should not grow for this: one goes in, one comes out.
* The generated inputs must be able to imitate the encoding's own framing, or they explore the uninteresting part of the space.
* The property must be verifiable as non-vacuous, per the standing obligation in
  [sp-011](sp-011-surrogate-id-never-crosses-the-api-boundary.md).

## Considered Options

* jqwik, replacing easy-random (chosen)
* Keep easy-random and hand-roll randomised loops over its objects
* Neither: extend the example-based tests

## Decision Outcome

Chosen option: **jqwik replaces easy-random**.

1. `net.jqwik:jqwik` SHALL be a `testImplementation` dependency, and `org.jeasy:easy-random-core`
   SHALL be removed — it had no usages, and its exclusion of `classgraph` for CVE-2021-47621 goes with it.
2. Encodings whose contract is injectivity — `ContentFingerprint.canonicalize` and
   `UserKeyGenerator` — SHALL be covered by properties, not only examples.
3. A property SHALL generate the collision **structurally** rather than hope to encounter it. Two independently generated tuples practically never collide: verified, a property
   comparing two such tuples passed 2000 tries against an encoding deliberately broken to a bare `field + "|"` join. Re-grouping the same characters across a field boundary catches
   that on the first try, so the properties re-split and merge adjacent fields.
4. Generated alphabets SHALL include the encoding's own syntax characters (`:` separator, `;`
   terminator, `~` null marker, digits that can imitate a length prefix). Random prose explores almost none of the space that matters.
5. Every property SHALL be verified against a deliberately broken implementation before it is trusted, and the result recorded in the test's javadoc.

### Positive Consequences

* The invariant is stated once, and holds for inputs nobody enumerated.
* Net dependency count unchanged, and the remaining one is actually used.
* jqwik shrinks a failure to a minimal counterexample, so a regression arrives as
  `["a", "b"]` vs `["ab"]` rather than a wall of generated data.

### Negative Consequences

* A second test idiom alongside JUnit's: `@Property`/`@ForAll`/`@Provide` is unfamiliar until read. Kept to the two encoding classes where it pays, rather than spread across the
  suite.
* A property that looks rigorous can be vacuous — the failure mode this ADR's clause 3 exists to prevent, and it was hit once during the work rather than in theory.
* Generated tests are non-deterministic across runs by design; jqwik reports the seed of a failure, which has to be used to reproduce it.

## Pros and Cons of the Options

### jqwik, replacing easy-random (chosen)

* Good, because properties, shrinking, and targeted generators are the tool the problem calls for.
* Good, because it removes an unused dependency in the same change.
* Bad, because it introduces a second testing idiom.

### Keep easy-random and hand-roll randomised loops

* Good, because no dependency change at all.
* Bad, because easy-random populates objects, it does not generate adversarial strings, shrink a counterexample, or report a reproducible seed — all of which would then be
  hand-built.
* Bad, because it keeps a dependency whose only justification would be this workaround.

### Neither: extend the example-based tests

* Good, because it is the smallest possible change.
* Bad, because it cannot cover what the examples were always going to miss: the framing collision reachable with ordinary free-text data (requirement text, project names, and
  review comments).

## Links

* Covers `ContentFingerprintPropertyTest` and `UserKeyGeneratorTest`, and the encodings documented in
  `ContentFingerprint` and `UserKeyGenerator`.
* Adopts the non-vacuity obligation from [sp-011](sp-011-surrogate-id-never-crosses-the-api-boundary.md)
  for properties as well as ArchUnit rules.
