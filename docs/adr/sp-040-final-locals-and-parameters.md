# ADR sp-040: Java locals and parameters are final unless they are reassigned

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-12-04

## Context and Problem Statement

sp-024 requires explicit local types and `final` for immutable fields and constants, but it does not say whether local variables and parameters should be `final`. Without a
stated rule, a reader cannot tell from a declaration whether a value is meant to change and has to read the rest of the method to check. Should locals and parameters be
`final`, and how is that checked?

## Decision Drivers

* A declaration should show whether its value can change, without reading the rest of the method.
* The rule should match the code already in the repository, so new code does not look out of place.
* Exceptions should be limited to what the language or the code actually requires.
* The rule should be checked by Checkstyle, as sp-024 is, rather than left to review.

## Considered Options

* Option A: `final` on locals and parameters by default, omitted only where the variable is reassigned.
* Option B: `final` only on locals that are assigned once, with no rule for parameters.
* Option C: no rule; `final` is at the author's discretion.

## Decision Outcome

Chosen option: "Option A", because it gives one rule that a reader can apply at every declaration, and the existing code already follows it.

Java source under `src/main/java`, `src/test/java` and `src/itest/java` SHALL follow these rules:

1. Local variables and method or constructor parameters SHALL be declared `final`.
2. A local variable MAY omit `final` only when the code assigns it more than once, for example an accumulator, a loop counter or a value reset inside a loop.
3. Enhanced `for` loop variables and catch parameters follow the same rule.
4. Lambda parameters are exempt; locals declared inside a lambda body follow rules 1 and 2.
5. Mutable persistence entities, configuration binding properties and intentionally mutable state keep their existing form, as sp-024 already exempts them. Their fields and
   framework-required setters are not locals or parameters and are outside this rule.
6. Generated OpenAPI output is generator-owned and is not changed to satisfy this rule.
7. Checkstyle enforces rules 1 to 3 in the standard build with the `FinalParameters` (methods, constructors, catch parameters and enhanced `for` variables) and
   `FinalLocalVariable` checks.

## Consequences

* Only variables that are reassigned lack `final`, so a reviewer sees them at a glance.
* `./gradlew check` fails on a missing `final`, so the rule does not depend on review.
* Abstract and interface method parameters have no body to reassign them and are not checked.

## Pros and Cons of the Options

### Option A: final by default, omitted only when reassigned

* Good, because the rule is simple and applies at every declaration.
* Good, because the existing code already conforms, so enforcement needs no rewrite.
* Bad, because declarations are longer.

### Option B: final on single-assignment locals only

* Good, because it requires no judgement about reassignment for locals.
* Bad, because it leaves parameters unspecified, which is where most unintended reassignment happens.

### Option C: no rule

* Good, because nothing changes and nothing needs enforcing.
* Bad, because declarations stop saying whether a value can change.

## Links

* Extends [sp-024](sp-024-local-variable-type-inference.md), which requires `final` for immutable fields and constants.
