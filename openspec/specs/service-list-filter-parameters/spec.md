---
sidebar_label: Service List Filter Parameters
---

# Service List Filter Parameters Specification

## Purpose

Defines how list/query REST operations declare their filter inputs in the OpenAPI contract, so generated interfaces stay stable as filters grow and the shape is consistent across
endpoints. Codified as ADR `sp-002`.

## Requirements

### Requirement: List filter parameters are grouped into a single object parameter

An OpenAPI GET (list/query) operation that declares **more than two** filter query parameters SHALL express them as a single reusable object parameter rather than as separate
top-level query parameters. The object parameter SHALL be declared `in: query`, `style: form`, `explode: true`, and its schema SHALL be a reusable `components/schemas` object whose
properties are the individual filter fields (carrying their own types and any validation constraints such as `maxLength`). The parameter itself SHOULD be a reusable
`components/parameters` entry so other operations can reuse it.

`explode: true` form serialization SHALL preserve the flat query string (`?field=value&…`), so grouping the fields into an object is a request-shape and code-generation change only
and SHALL NOT change the wire contract, the response, or the operation's `x-security`. Operations with two or fewer filter parameters MAY keep them as top-level query parameters.
Path parameters, pagination parameters (`x-spring-paginated`), and header parameters (e.g. idempotency keys) are not filter parameters and are excluded from the count.

#### Scenario: List operation with more than two filters uses an object parameter

- **WHEN** an OpenAPI list operation needs more than two filter query fields
- **THEN** the operation declares one `filter` object parameter (`style: form, explode: true`) referencing a reusable `components/schemas` object holding those fields
- **AND** the code generator emits a single object argument on the operation interface method (alongside any injected `Pageable`), not one argument per field

#### Scenario: Grouping filters does not change the wire contract

- **WHEN** a caller sends the same filter field values as query parameters before and after the fields are grouped into the object parameter
- **THEN** the query string is identical and the operation returns the same result, because `explode: true` form serialization keeps the flat `?field=value` shape

#### Scenario: Per-field validation constraints are declared on the object schema

- **WHEN** a filter field carries a validation constraint (e.g. `maxLength`)
- **THEN** the constraint is declared on the corresponding property of the object schema so it remains part of the published contract
- **AND** whether that constraint is enforced at the web boundary depends on whether the code generator emits the equivalent bean-validation annotation on the generated model
  property (a generator that does not emit model-property validation moves enforcement to the gateway or the persistence layer, not the web boundary)

#### Scenario: GET /projects adopts the object filter parameter

- **WHEN** the `GET /projects` (`listProjects`) operation is defined
- **THEN** its `projectType`, `projectScope`, `projectRef`, `status` (multi-value), `host` (multi-value), `visibility` (multi-value), and `name` filters are grouped into a single
  `ProjectsFilter` object parameter, and the generated `listProjects` method takes a `ProjectsFilter` argument plus `Pageable`
- **AND** the multi-value `status`, `host`, and `visibility` fields are declared as array properties whose `explode: true` form serialization keeps the repeated flat query shape
  (`?status=…&status=…&host=…&visibility=…`)
