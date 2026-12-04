# ADR sp-014: Use a Spring Modulith modular monolith

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-13

Technical Story: Keep the first workflow modular without introducing distributed-system overhead.

## Context and Problem Statement

The MVP has one workflow and one database, but it already contains distinct capabilities with boundaries that should be visible in the codebase. The architecture must preserve
those boundaries without adding network and deployment complexity before the product requires independent scaling.

## Decision Drivers

* Preserve explicit module boundaries and transactional consistency.
* Keep local development and deployment operationally simple.
* Allow independent extraction later if a module gains that need.

## Considered Options

* One Spring Boot deployable enforced by Spring Modulith.
* Independent microservices for each capability.
* A separate frontend backend-for-frontend alongside service decomposition.

## Decision Outcome

Chosen option: "one Spring Boot deployable enforced by Spring Modulith", because the MVP has no independent scaling or deployment requirement and a modular monolith preserves
boundaries without premature operational overhead.

The deployable SHALL contain the `project`, `openspec`, `validation`, `review`, `comment`, `activity`, and `account` modules, with module boundaries verified by Spring Modulith.

### Positive Consequences

* Module boundaries and transactional consistency remain explicit.
* Deployment and local development remain simple.

### Negative Consequences

* Modules share one runtime and database until a later extraction decision.
