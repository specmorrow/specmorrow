## MODIFIED Requirements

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
