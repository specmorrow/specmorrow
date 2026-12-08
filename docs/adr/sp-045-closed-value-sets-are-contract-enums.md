# ADR sp-045: A closed set of values is an enum in the OpenAPI contract

* Status: proposed
* Deciders: @mdasberg
* Date: 2026-12-08

Technical Story: A field that takes one of a small, known set of values can be built as application configuration with an in-service check, or as an enum in the contract. The contract is the better home.

## Context and Problem Statement

A field that takes one of a small, known set of values (a type, a category, a status) can be held as application configuration with an in-service check, or as an enum in the contract. Configuration needs a properties class, a start-up check and a service check, and keeps the set out of the contract, so the frontend and the API documentation do not know it (sp-015).

## Decision Outcome

Chosen option: "enum in the OpenAPI contract", because the contract is the source of truth (sp-015), the generated server and TypeScript client types carry the set, and a value outside it is refused at the boundary without service code.

* A field whose values are a closed set the platform names SHALL be an `enum` in `openapi/`, in its own schema under `openapi/components/schemas/` and referenced with `$ref`. A new value is added to the enum.
* It SHALL NOT be a `@ConfigurationProperties` set, a string checked against one in a service, or a lookup table, unless the set differs per deployment at runtime. A set that must change without a release is a different decision and needs its own ADR.
* A value outside the enum SHALL be answered with 400 naming the field and never echoing the value, in the module's validation advice (sp-006).
* A rule between fields (for example a category only for one type) stays in the mutation service (sp-004).
* An entity holds the value as the generated enum with `@Enumerated(EnumType.STRING)`, never as an ordinal, so the column stores the constant name and the mapper needs no conversion.
* A requirement states the closed set as business behaviour and does not name the enum (sp-038).

## Consequences

* Good, because the backend, the frontend and the API documentation share one definition of the set.
* Good, because a value outside the set needs no service code to refuse.
* Bad, because a new value needs a release.
* No existing `@ConfigurationProperties` class holds a set of allowed request values, so nothing needs migrating.

## Mechanical test

None yet. Review checks that no `@ConfigurationProperties` record holds a set of allowed values for a request field.

## Links

* [sp-004: Service decomposition: one mutation service and one query service per aggregate](sp-004-mutation-and-query-services.md)
* [sp-006: Request validation: generated bean-validation vs in-service accumulation, chosen per module](sp-006-request-validation-bean-vs-in-service.md)
* [sp-015: OpenAPI is the HTTP contract source of truth](sp-015-openapi-source-of-truth.md)
* [sp-038: Requirements state business behaviour, not the API](sp-038-requirements-state-business-behaviour.md)
