# ADR sp-024: Explicit local types and four-space Java formatting

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-16

## Context and Problem Statement

The Java codebase uses `.editorconfig` with four-space indentation and relies on explicit declarations to make types visible at the point of use. Local type inference and mixed formatting made newly added code look different from the established repository style.

## Decision Drivers

* Keep declarations immediately understandable without navigating to method signatures.
* Match the four-space indentation already declared in `.editorconfig`.
* Enforce the convention mechanically in the standard Gradle check.

## Decision Outcome

1. Java local variables SHALL use explicit types. The `var` keyword SHALL NOT be used.
2. Java source under `src/main/java`, `src/test/java`, and `src/itest/java` SHALL follow the repository's four-space `.editorconfig` indentation and Checkstyle whitespace and import-order rules.
3. Immutable dependency fields and constants SHALL be `final`. Mutable persistence entities, configuration binding properties, and intentionally mutable state are exempt where mutability is required by their framework or behavior.
4. Checkstyle SHALL reject `var` declarations and enforce Java indentation as part of the standard build.

## Consequences

* New and touched Java code uses explicit local types and four-space indentation.
* Existing authored Java files follow the same indentation, whitespace, and import-order conventions.
* Generated OpenAPI output remains generator-owned and is not manually formatted.
