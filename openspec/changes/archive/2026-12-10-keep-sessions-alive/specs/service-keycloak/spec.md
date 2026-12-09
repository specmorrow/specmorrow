## ADDED Requirements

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
