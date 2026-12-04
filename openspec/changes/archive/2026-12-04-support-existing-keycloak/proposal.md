## Why

The distribution (`infra/dist/compose.yaml`) always starts its own Keycloak and its database. Teams that already run Keycloak cannot point Specmorrow at it:

- The Compose file fixes the internal URL `http://keycloak:8080` and the realm `specmorrow`, and makes the app wait for the bundled Keycloak.
- The backend manages accounts with a password grant on `admin-cli` in the `master` realm. On a shared Keycloak, that means handing Specmorrow full administrator credentials for every realm.

The backend already reads its Keycloak locations from the environment. The changes below make the distribution use them, and limit account administration to Specmorrow's own realm.

## What Changes

- **BREAKING** (configuration): the backend gets its Keycloak admin API token from a confidential client with a service account in the configured realm (client credentials grant). It no longer uses the `master` realm, `admin-cli` or an administrator's username and password. `KEYCLOAK_ADMIN_USERNAME` and `KEYCLOAK_ADMIN_PASSWORD` are replaced by `KEYCLOAK_ADMIN_CLIENT_ID` (default `specmorrow-admin`) and `KEYCLOAK_ADMIN_CLIENT_SECRET`.
- The production and local realm imports add the `specmorrow-admin` client. Its service account gets only the `realm-management` roles that account management needs.
- In `infra/dist/compose.yaml`, the bundled Keycloak and its database are in the Compose profile `keycloak`. `infra/dist/.env.example` turns the profile on, so the default install stays the same. Without the profile, only PostgreSQL and Specmorrow start.
- Every Keycloak location reaches the app from `.env`: `KEYCLOAK_URL` (public), `KEYCLOAK_INTERNAL_URL` (backend to Keycloak, default `http://keycloak:8080`), `KEYCLOAK_REALM` (default `specmorrow`) and `KEYCLOAK_CLIENT_ID` (default `specmorrow-web`).
- `docs/production.md` documents both modes, and lists what an existing realm must provide.

## Non-goals

- Identity providers other than Keycloak. Account management uses the Keycloak admin API.
- Other names for the realm roles. The roles stay `USER`, `REVIEWER`, `EXTERNAL_REVIEWER` and `ADMIN`.
- Creating the realm in an existing Keycloak automatically. The operator imports or creates it.
- Caching the admin token. Today the backend gets a new token for every call, and this change keeps that.

## Capabilities

### New Capabilities

- `service-distribution`: what the distribution Compose stack runs, and how it is configured with the bundled Keycloak or an existing one.

### Modified Capabilities

- `service-keycloak`: account administration uses a realm-scoped service account. The local realm provides the admin client.

## Impact

- Backend: `KeycloakAdminProperties` (`client-id`, `client-secret` replace `username`, `password`), and `KeycloakAdminClient.bearer()` (token endpoint and grant). Also `application-{dev,prod}.yaml` and the itest `application-itest.yaml`.
- Integration tests: seven WireMock token stubs move from `/realms/master/...` to `/realms/specmorrow/...` (account tests, `DecisionImportITestFixture`, `MentionITestFixture`).
- Keycloak imports: `infra/dist/keycloak/realm-specmorrow-prod.json` and `realm-specmorrow.json`.
- Distribution: `infra/dist/compose.yaml`, `infra/dist/.env.example`, `docs/production.md`, `README.md` (the production paragraph).
- Existing installs: none have been released. Someone running a pre-release stack must add the `specmorrow-admin` client by hand, because a realm is only imported into an empty database.
- ADR: new `sp-037`, which amends sp-017 (admin API access) and sp-036 (the distribution).
