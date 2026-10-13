---
sidebar_label: Service Keycloak Security
---

# Service Keycloak Security Specification

## Purpose

Keycloak-backed OIDC authentication and role mapping for the Specmorrow API, including the resource-server boundary and the access view for external reviewers.

## Requirements

### Requirement: The API validates Keycloak-issued JWTs

The system SHALL run as an OAuth2 Resource Server and validate bearer JWTs issued by the configured Keycloak realm. The issuer and JWK-set locations SHALL be supplied through
environment/profile configuration rather than embedded in application code. Local development SHALL default to the `specmorrow` realm at the local Keycloak instance, while
production SHALL require explicitly configured issuer and JWK-set locations.

#### Scenario: A valid local token is accepted

- **WHEN** a request carries a valid JWT issued by the local `specmorrow` realm
- **THEN** Spring Security authenticates the request and exposes the token subject as the authenticated principal

#### Scenario: An invalid token is rejected

- **WHEN** a request carries a missing, expired, malformed, or unverifiable bearer token
- **THEN** the request is not authenticated and the protected resource is not executed

### Requirement: API authentication boundaries are explicit

Requests under `/api/**` SHALL require authentication. `/health/**` and `/error` SHALL remain publicly accessible for platform health and error handling. Other non-API routes SHALL
remain permitted unless a more specific security rule protects them.

#### Scenario: An unauthenticated API request is rejected

- **WHEN** an unauthenticated caller requests a route under `/api/**`
- **THEN** the request is denied by the resource-server security chain

#### Scenario: Health checks remain public

- **WHEN** an unauthenticated caller requests `/health/**`
- **THEN** the health endpoint is served without a bearer token

### Requirement: Keycloak realm roles become Spring authorities

The system SHALL read roles from the JWT `realm_access.roles` claim and expose each role as a Spring authority with the `ROLE_` prefix. The managed Specmorrow roles SHALL be
`USER`, `REVIEWER`, `EXTERNAL_REVIEWER`, and `ADMIN`.

#### Scenario: A reviewer role is mapped

- **WHEN** a token contains `REVIEWER` in `realm_access.roles`
- **THEN** the authenticated principal has the `ROLE_REVIEWER` authority

#### Scenario: A token without realm roles is still authenticated

- **WHEN** a valid token contains no usable `realm_access.roles` collection
- **THEN** the request is authenticated but receives no role-derived authorities

### Requirement: Method-level authorization is available

The system SHALL enable Spring method security so application services and controllers MAY enforce role- or authority-specific access in addition to the HTTP route boundary.

#### Scenario: A method security rule denies an insufficient role

- **WHEN** an authenticated caller invokes a method requiring an authority they do not possess
- **THEN** Spring Security denies the method invocation

### Requirement: External reviewers receive a redacted change view

The change API SHALL identify callers with `ROLE_EXTERNAL_REVIEWER` and SHALL return requirement text while redacting scenario content for that role. Non-external reviewers MAY
receive the complete change content when authorized.

#### Scenario: External reviewer reads a change

- **WHEN** an authorized external reviewer requests a change
- **THEN** the response includes requirement text and omits scenario content

#### Scenario: Internal reviewer reads a change

- **WHEN** an authorized internal reviewer requests a change
- **THEN** the response may include the complete change content, including scenarios

### Requirement: Keycloak administration uses configured realm settings

Any Keycloak Admin API integration SHALL use the configured admin base URL, realm, admin credentials, and `specmorrow-web` client ID. Managed role updates SHALL preserve the
service's role set: every managed account has `USER`, while reviewer, external-reviewer, and admin capabilities add the corresponding managed roles.

#### Scenario: Local administration uses the Specmorrow realm

- **WHEN** the local profile is active without overrides
- **THEN** administrative calls target the local Keycloak instance and the `specmorrow` realm using the `specmorrow-web` client configuration

#### Scenario: Admin role assignment includes reviewer access

- **WHEN** an account is assigned the `ADMIN` role
- **THEN** the managed role set includes `USER`, `REVIEWER`, and `ADMIN`

### Requirement: Local Keycloak provides an application administrator

The local Keycloak realm import SHALL provide an enabled `admin` user with a development-only password and the `USER`, `REVIEWER`, and `ADMIN` realm roles.

#### Scenario: Sign in as the local application administrator

- **WHEN** a developer signs in to the local `specmorrow` realm using the documented default credentials
- **THEN** the issued token contains the `USER`, `REVIEWER`, and `ADMIN` realm roles
