# ADR sp-019: API access and external identifier handling

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-14

Technical Story: Apply API security and identifier guidance to Specmorrow's Keycloak protected API.

## Context and Problem Statement

Specmorrow exposes project-scoped APIs authenticated through Keycloak. API access must not disclose inaccessible resources, and external identity-provider subjects must not become URL or log identifiers. API access guidance also distinguishes strict access to a single resource from filtering collection results.

## Decision Drivers

* Keep project-scoped access checks consistent across endpoints.
* Avoid exposing external identity identifiers in URLs and logs.
* Preserve the OpenAPI contract as the API source of truth.

## Decision Outcome

* REST endpoints SHALL have explicit method-level access metadata using Spring Security (`@PreAuthorize` or `@PermitAll`) and SHALL enforce the relevant role or authenticated-access requirement. `@PermitAll` is only for endpoints whose OpenSpec requirements explicitly allow anonymous access.
* Access to a single resource identified by a path parameter SHALL be strict: inaccessible and missing resources SHALL produce the same non-disclosing response where required by the capability specification.
* Collection filtering SHALL return only the accessible subset, including an empty result when no requested resources are accessible, where the endpoint supports filtering.
* Direct PII SHALL NOT appear in URLs or application logs. Search by direct PII SHALL use POST under a `*/search` path.
* External identifiers, including identity-provider subjects, SHALL NOT appear in URL path parameters or application logs. Internal references may be used in paths.
* API requests and responses SHALL use DTOs, not persistence entities.

These rules apply alongside the authorization rules in OpenSpec and ADR sp-017. Any API behavior change SHALL first be reflected in the relevant OpenSpec contract and generated client interfaces.

## Consequences

* Member-removal APIs that currently place a Keycloak subject in the path require an OpenSpec and OpenAPI update before implementation changes.
* Endpoint annotations complement authorization enforced in services and the security filter chain; they do not replace resource-scoped checks.
* Collection filtering semantics are specified per endpoint; this ADR does not make project lists visible to users who lack membership. [sp-027](sp-027-admin-role-grants-project-access.md) grants that visibility to the `ADMIN` role only.

## Links

* [sp-015: OpenAPI source of truth](sp-015-openapi-source-of-truth.md)
* [sp-017: Keycloak resource server](sp-017-keycloak-resource-server.md)
