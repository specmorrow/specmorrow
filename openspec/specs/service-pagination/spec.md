---
sidebar_label: Service Pagination
---

# Service Pagination Specification

## Purpose

Shared serialization of paginated API responses.

## Requirements

### Requirement: Paged response serialization

The system SHALL register a `PagingJacksonHttpMessageConverter` so that Spring Data `Page`/paging responses serialize consistently using the application's shared `ObjectMapper`.

#### Scenario: Endpoint returns a paged result

- **WHEN** a controller returns a paginated result
- **THEN** the response body is serialized using the shared `ObjectMapper` configuration (including its registered modules and inclusion rules)

### Requirement: Paginated operations are generated with `x-spring-paginated`

An OpenAPI operation that returns a paginated list SHALL carry the
`x-spring-paginated: true` vendor extension. The generated interface method for such an operation SHALL return Spring Data `Page<T>` with a `Pageable`
parameter injected (rather than a plain `List<T>` with explicit `page`/`size`
query parameters), so that the declared `Page` return type engages the
`PagingJacksonHttpMessageConverter` from the "Paged response serialization"
requirement.

#### Scenario: List operation declared paginated

- **WHEN** an OpenAPI list operation sets `x-spring-paginated: true`
- **THEN** the generated interface method returns `Page<T>` and accepts an injected `Pageable`
- **AND** the controller returns the `Page` directly, with paging headers (`X-Page`, `X-Size`, `X-Total-Count`, `X-Has-Next-Page`) added by the converter — no per-controller header
  handling
