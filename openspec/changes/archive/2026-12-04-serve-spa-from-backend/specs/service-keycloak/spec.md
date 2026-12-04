## MODIFIED Requirements

### Requirement: API authentication boundaries are explicit

Requests under `/api/**` SHALL require authentication. `/health/**` and `/error` SHALL remain publicly accessible for platform health and error handling. Other non-API routes SHALL
remain permitted unless a more specific security rule protects them.

#### Scenario: An unauthenticated API request is rejected

- **WHEN** an unauthenticated caller requests a route under `/api/**`
- **THEN** the request is denied by the resource-server security chain

#### Scenario: Health checks remain public

- **WHEN** an unauthenticated caller requests `/health/**`
- **THEN** the health endpoint is served without a bearer token

#### Scenario: The app shell is public
- **WHEN** an unauthenticated browser requests the app, one of its files, an app route or `/runtime-config.js`
- **THEN** the response is served without a bearer token
