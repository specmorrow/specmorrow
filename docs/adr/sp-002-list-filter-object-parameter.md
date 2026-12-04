# ADR sp-002: List filter parameters: group more than two into a single object parameter

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-13

Technical Story: Keep generated list-endpoint signatures stable and readable as filters grow, instead of adding one more positional query argument per new filter field.

## Context and Problem Statement

The service's REST contract is defined in OpenAPI (`openapi/specmorrow.yaml`) and code-generated with `org.openapi.generator`
(`interfaceOnly: true`). `GET /projects` declared its five filter fields (`projectType`, `projectScope`, `projectRef`, `status`, `projectName`) as five loose top-level query
parameters, which the generator turns into five positional `@RequestParam` arguments on the `listProjects` interface method. Every new filter field grows that signature by one more
positional argument, and the same loose-parameter shape would be repeated on every future list endpoint. How should list/query endpoints declare their filter inputs so signatures
stay stable and the pattern is consistent across the service?

## Decision Drivers

* Stable signatures — adding a filter field should be a schema-property change, not a new method argument.
* Consistency — one documented shape for every list endpoint's filter inputs.
* No wire-contract change — clients and the gateway must see the same query string.
* Reuse — filter groupings should be shareable across operations.
* No new tooling — must work with the existing OpenAPI + `org.openapi.generator` stack.

## Considered Options

* Group filters into a single `style: form, explode: true` object parameter backed by a reusable `components/schemas` object, above a threshold of filter count.
* Keep loose top-level query parameters (status quo).
* Move filters into a JSON request body (`POST /…/search`).

## Decision Outcome

Chosen option: "single `style: form, explode: true` object parameter", because it collapses many loose arguments into one typed, reusable object while
`explode: true` form serialization keeps the exact same flat query string — so it is a request-shape and code-generation change only, with no wire-contract change and no move away
from `GET`.

The rule:

1. **Threshold.** A `GET` (list/query) operation with **more than two** filter query parameters SHALL group them into a single object query parameter. Two or fewer filter
   parameters MAY stay as loose top-level query parameters.
2. **Shape.** The grouped parameter SHALL be `in: query`, `style: form`, `explode: true`, with a schema that is a reusable `components/schemas` object whose properties are the
   individual filter fields, each carrying its own type and validation (`maxLength`, enum `$ref`, etc.). The parameter itself SHOULD be a reusable `components/parameters` entry.
3. **What counts.** Only filter fields count toward the threshold. Path parameters, the `x-spring-paginated` pagination parameter, and header parameters (e.g. `Idempotency-Key`)
   are excluded.
4. **No behaviour change.** Grouping SHALL NOT change the wire query string, the response, or the operation's `x-security`. `explode: true` preserves the flat `?field=value&…`
   serialization, so existing callers and the gateway are unaffected.

First application — `GET /projects`:

```yaml
components:
    schemas:
        ProjectsFilter:
            type: object
            properties:
                projectType: { $ref: '#/components/schemas/ProjectType' }
                projectScope: { $ref: '#/components/schemas/ProjectScope' }
                projectRef: { type: string, maxLength: 64 }
                status: { $ref: '#/components/schemas/ProjectStatus' }
                projectName:
                    type: string
                    maxLength: 140
                    description: Filters against the project name and connected repository metadata.
    parameters:
        ProjectsFilter:
            name: filter
            in: query
            required: false
            style: form
            explode: true
            schema:
                $ref: '#/components/schemas/ProjectsFilter'

paths:
    /projects:
        get:
            operationId: listProjects
            x-spring-paginated: true
            parameters:
                -   $ref: '#/components/parameters/ProjectsFilter'
```

The generated `listProjects` then takes a `ProjectsFilter` argument plus the injected `Pageable`.

### Positive Consequences

* Adding a filter field is a schema-property change; the generated method signature is stable.
* One documented, reusable shape for every list endpoint's filters.
* Filter field constraints (e.g. `maxLength`) stay declared on the object schema, so they remain part of the published OpenAPI contract.
* Zero wire-contract change; no caller or gateway coordination.

### Negative Consequences

* One extra `components/schemas` + `components/parameters` pair per grouped filter set.
* Relies on the generator collapsing a `form/explode:true` object parameter into a single argument; the generated interface MUST be inspected when first adopting the pattern (and
  pinned by the version in `gradle/libs.versions.toml`).
* Whether a field's declared constraint is *enforced at the web boundary* depends on the generator emitting the equivalent bean-validation annotation on the model property. This
  repo's generator does not (the generated `ProjectsFilter` model has no `@Size`), so the length check the old loose `@RequestParam`s performed is dropped — enforcement moves to
  the gateway or the persistence layer. Accepted for `GET /projects`; restoring model-property validation is a separate codegen-template concern.

## Pros and Cons of the Options

### Single object parameter (`form`, `explode: true`)

* Good, because signatures stay stable as filters grow and the grouping is reusable.
* Good, because `explode: true` keeps the wire query string unchanged — no caller impact.
* Good, because it uses only the existing OpenAPI + generator stack.
* Bad, because it depends on generator behaviour that must be verified per generator version.

### Keep loose top-level query parameters (status quo)

* Good, because zero effort and no generator dependency.
* Bad, because every new filter field grows the method signature and the loose shape is duplicated on every list endpoint.

### Move filters into a JSON request body (`POST /…/search`)

* Good, because arbitrarily rich filters and no query-string limits.
* Bad, because it turns a read into a `POST`, breaks caching/idempotency semantics, and changes the wire contract and the gateway `x-security` shape — far beyond the problem.

## Links

* Applied by OpenSpec change `list-projects-filter-object` (capability `service-list-filter-parameters`).
* Governs request-parameter shape only; filtering semantics, view-scoping, and pagination (`service-pagination`, `project` "List projects") are unchanged.
