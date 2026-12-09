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

- **WHEN** a request carries a valid JWT issued by the local `specmorrow` realm with audience `specmorrow-api`
- **THEN** Spring Security authenticates the request and exposes the token subject as the authenticated principal

#### Scenario: An invalid token is rejected

- **WHEN** a request carries a missing, expired, malformed, or unverifiable bearer token
- **THEN** the request is not authenticated and the protected resource is not executed

### Requirement: API authentication boundaries are explicit

Requests under `/api/**` and to the MCP endpoint `/mcp` SHALL require authentication. `/health/**`, `/error` and `/.well-known/oauth-protected-resource` SHALL remain publicly
accessible for platform health, error handling and MCP authorization discovery. Other non-API routes SHALL remain permitted unless a more specific security rule protects them.
An unauthenticated `/mcp` request SHALL receive a `WWW-Authenticate` challenge that points to the protected-resource metadata.

#### Scenario: An unauthenticated API request is rejected

- **WHEN** an unauthenticated caller requests a route under `/api/**`
- **THEN** the request is denied by the resource-server security chain

#### Scenario: Health checks remain public

- **WHEN** an unauthenticated caller requests `/health/**`
- **THEN** the health endpoint is served without a bearer token

#### Scenario: The app shell is public

- **WHEN** an unauthenticated browser requests the app, one of its files, an app route or `/runtime-config.js`
- **THEN** the response is served without a bearer token

#### Scenario: An unauthenticated MCP request is challenged

- **WHEN** an unauthenticated caller sends a request to `/mcp`
- **THEN** the response is `401` with a `WWW-Authenticate: Bearer` header whose `resource_metadata` names `/.well-known/oauth-protected-resource`

#### Scenario: Protected-resource metadata is public

- **WHEN** an unauthenticated caller requests `/.well-known/oauth-protected-resource`
- **THEN** the response names the `/mcp` resource and the configured Keycloak issuer as its authorization server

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

Any Keycloak Admin API integration SHALL use the configured admin base URL, realm, and `specmorrow-web` client ID. It SHALL get its access token with the client credentials grant at the configured realm's token endpoint, using the configured admin client ID and client secret. It SHALL NOT request a token from the `master` realm, and SHALL NOT use a user's password. Managed role updates SHALL preserve the service's role set: every managed account has `USER`, while reviewer, external-reviewer, and admin capabilities add the corresponding managed roles.

#### Scenario: Local administration uses the Specmorrow realm

- **WHEN** the local profile is active without overrides
- **THEN** administrative calls target the local Keycloak instance and the `specmorrow` realm using the `specmorrow-web` client configuration

#### Scenario: The admin token comes from the configured realm

- **WHEN** the system calls the Keycloak Admin API
- **THEN** it first requests a token from `/realms/{realm}/protocol/openid-connect/token` of the configured realm with `grant_type=client_credentials` and the configured admin client ID and secret
- **AND** it sends no request to the `master` realm

#### Scenario: A rejected admin client fails the call

- **WHEN** the token endpoint rejects the configured admin client ID or secret
- **THEN** the administrative call fails and no account data is changed

#### Scenario: Admin role assignment includes reviewer access

- **WHEN** an account is assigned the `ADMIN` role
- **THEN** the managed role set includes `USER`, `REVIEWER`, and `ADMIN`

### Requirement: Local Keycloak provides an application administrator

The local Keycloak realm import SHALL provide an enabled `admin` user with a development-only password and the `USER`, `REVIEWER`, and `ADMIN` realm roles. It SHALL also provide the confidential `specmorrow-admin` client with a development-only secret. The client's service account SHALL hold the `realm-management` roles `view-users`, `manage-users` and `view-realm`, and the local profile SHALL use this client by default.

#### Scenario: Sign in as the local application administrator

- **WHEN** a developer signs in to the local `specmorrow` realm using the documented default credentials
- **THEN** the issued token contains the `USER`, `REVIEWER`, and `ADMIN` realm roles

#### Scenario: The local backend manages accounts without the master realm

- **WHEN** the backend runs with the local profile against the local Keycloak and an administrator lists accounts
- **THEN** the accounts are returned, using a token issued to `specmorrow-admin` by the `specmorrow` realm

### Requirement: Production trusts a configured list of token issuers

In production the system SHALL accept a bearer token only when its `iss` claim equals one of the issuer URLs in `specmorrow.keycloak.issuer-uris`, set from the comma-separated
`KEYCLOAK_ISSUER_URIS`. A match SHALL be exact; a token from another realm or host SHALL be rejected. Signing keys SHALL come from the separately configured JWK-set location, so
the backend MAY reach Keycloak through an internal URL while browsers use the public one. Production SHALL NOT start without the issuer list. Other profiles MAY validate a single
configured issuer instead.

#### Scenario: A token from a second trusted issuer is accepted

- **WHEN** the issuer list holds the public Keycloak URL and a second host name, and a validly signed token carries the second issuer
- **THEN** the token passes issuer validation

#### Scenario: A token from an untrusted issuer is rejected

- **WHEN** a validly signed token carries an issuer that is not in the list
- **THEN** the request is not authenticated

#### Scenario: A token without an issuer is rejected

- **WHEN** a token has no `iss` claim
- **THEN** the request is not authenticated

### Requirement: Tokens must be issued for Specmorrow

A token SHALL be accepted only when its `aud` claim contains the configured Specmorrow audience. Local development SHALL default the audience to `specmorrow-api` and production SHALL require it explicitly.

#### Scenario: A token issued for another audience is rejected

- **WHEN** a request carries a correctly signed, unexpired JWT from the configured realm whose `aud` claim does not contain the configured Specmorrow audience
- **THEN** the request is not authenticated and the protected resource is not executed, for both `/api/**` and `/mcp`

### Requirement: The web app renews an expiring session without a new sign-in

The web app SHALL renew the access token before it expires and SHALL use the renewed token for every later request. When an expired access token is found on page load and a refresh token is available, the app SHALL renew it instead of asking the user to sign in. When a renewal fails, the app SHALL treat the user as signed out.

#### Scenario: A renewed token is used for later requests

- **WHEN** the access token of a signed-in user is renewed in the background
- **THEN** the next request to the API carries the renewed token and the user stays signed in

#### Scenario: A reload with an expired token renews the session

- **WHEN** a user reloads the page, the stored access token has expired, and a refresh token is available
- **THEN** the app renews the access token and the user stays signed in

#### Scenario: A failed renewal signs the user out

- **WHEN** the identity provider refuses to renew the access token
- **THEN** the user is shown as signed out and can sign in again

### Requirement: Session limits differ per client type

The bundled realm SHALL issue access tokens that live for 5 minutes. It SHALL keep a session for up to 30 days idle and 90 days in total, so that MCP clients can stay signed in. The web client SHALL limit its own sessions to 8 hours idle and 24 hours in total.

#### Scenario: An MCP client keeps its session while it is used

- **WHEN** an MCP client renews its access token at least once every 30 days
- **THEN** it stays signed in for up to 90 days without a new sign-in

#### Scenario: A web session is shorter than an MCP session

- **WHEN** a web user is idle for more than 8 hours
- **THEN** the web session ends and the user signs in again, while an MCP session of the same realm is unaffected
