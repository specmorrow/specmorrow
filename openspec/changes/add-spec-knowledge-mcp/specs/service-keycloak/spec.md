## MODIFIED Requirements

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

## ADDED Requirements

### Requirement: Tokens must be issued for Specmorrow

A token SHALL be accepted only when its `aud` claim contains the configured Specmorrow audience. Local development SHALL default the audience to `specmorrow-api` and production SHALL require it explicitly.

#### Scenario: A token issued for another audience is rejected

- **WHEN** a request carries a correctly signed, unexpired JWT from the configured realm whose `aud` claim does not contain the configured Specmorrow audience
- **THEN** the request is not authenticated and the protected resource is not executed, for both `/api/**` and `/mcp`
