# ADR sp-017: Keycloak OIDC with a stateless resource server

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-13

Technical Story: Authenticate API requests with Keycloak OIDC while keeping the service stateless.

## Context and Problem Statement

The API needs authenticated, role-aware access without owning user passwords or maintaining server-side sessions. External reviewers also require a narrower data view at the change
API boundary.

## Decision Drivers

* Keep authentication and password storage in a standard identity provider.
* Validate tokens locally and keep the API stateless.
* Enforce role and external-reviewer data restrictions consistently.

## Considered Options

* Keycloak OIDC with Spring Security OAuth2 Resource Server.
* Custom authentication and password storage.
* Stateful server-side sessions for API authentication.

## Decision Outcome

Chosen option: "Keycloak OIDC with a stateless Spring Security OAuth2 Resource Server", because it provides an external identity provider, locally verifiable tokens, and no
server-side authentication session.

Keycloak SHALL issue OIDC tokens, and Spring Security SHALL validate them using an environment-configured issuer. The application SHALL map `USER`, `REVIEWER`, `EXTERNAL_REVIEWER`,
and `ADMIN` realm roles and enforce access in application services. External reviewers SHALL receive requirement text only; scenario content SHALL be redacted at the change API
boundary.

## Links

* Amended by [sp-037: Keycloak is administered through a realm-scoped service account, and the distribution may use an existing Keycloak](sp-037-realm-scoped-keycloak-administration.md) (admin API access)
* Implemented behavior is specified in `openspec/specs/service-keycloak/spec.md`.
