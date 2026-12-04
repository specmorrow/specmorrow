# Verification

## Traceability

| Scenario | Test |
|---|---|
| service-keycloak: Local administration uses the Specmorrow realm | `application-dev.yaml` defaults; local dev check (task 5.3) |
| service-keycloak: The admin token comes from the configured realm | `ListAccountsTest` "Should get the admin token from the app realm with the admin client" (form fields and no `/realms/master` request) |
| service-keycloak: A rejected admin client fails the call | `CreateAccountTest` "Should fail without changing Keycloak when the admin client is rejected" (5xx, no admin POST or PUT) |
| service-keycloak: Admin role assignment includes reviewer access | Unchanged behaviour; existing `CreateAccountTest` and `UpdateAccountTest` run against the new token stub |
| service-keycloak: Sign in as the local application administrator | Unchanged realm user; local dev check (task 5.3) |
| service-keycloak: The local backend manages accounts without the master realm | Local dev check (task 5.3) |
| service-distribution: The default install runs the bundled Keycloak | `scripts/check-dist-compose.sh` "bundled services"; bundled stack check (task 5.1) |
| service-distribution: An existing Keycloak needs no Keycloak container | `scripts/check-dist-compose.sh` "existing services"; existing-Keycloak check (task 5.2) |
| service-distribution: An existing Keycloak in another realm | `scripts/check-dist-compose.sh` "existing realm" |
| service-distribution: The bundled defaults | `scripts/check-dist-compose.sh` "bundled defaults" (also: no bootstrap admin credentials reach Specmorrow) |
| service-distribution: The admin client secret is required | `scripts/check-dist-compose.sh` "no secret" |
| service-distribution: Specmorrow manages accounts in the bundled Keycloak | Bundled stack check (task 5.1) |
| service-distribution: The admin client cannot sign in users | Bundled stack check (task 5.1): an authorization request for `specmorrow-admin` is refused |

`scripts/check-dist-compose.sh` runs in the CI job `distribution`. The stack checks (tasks 5.1 to 5.3) start real containers and are run by hand; their results are recorded below.

## Results (2026-12-04)

- `openspec validate support-existing-keycloak --strict`: valid.
- `scripts/check-spec-conventions.sh`: passes.
- `./gradlew check integrationTest`: passes, with 173 unit tests and 239 integration tests. It ran with `KEYCLOAK_PORT=8091 POSTGRES_PORT=5442`, because another local stack held 8081 and 5432.
- `scripts/check-dist-compose.sh`: passes. It fails against the previous `infra/dist/compose.yaml`.
- 5.1, the bundled stack, with the image from `jibDockerBuild`, Keycloak 26.3.5 and an empty volume:
  - Four services started, and `/health` returned 200.
  - Specmorrow's environment held no `KEYCLOAK_ADMIN*` bootstrap credentials.
  - Listing accounts returned 200.
  - Creating an account returned 201, with roles `REVIEWER` and `USER`.
  - Changing its roles to `ADMIN` returned 200, with `REVIEWER`, `ADMIN` and `USER`, and Keycloak shows the same mappings.
  - So `view-users`, `manage-users` and `view-realm` are enough.
  - An authorization request for `specmorrow-admin` returned 400. Keycloak refuses it at the redirect URI check, because the client has no redirect URIs, before it reaches the disabled standard flow.
- 5.2, an existing Keycloak: a separate Keycloak 26.3.5 with realm `engineering`, imported from `realm-specmorrow-prod.json` with its placeholders replaced, as `docs/production.md` describes. Without the profile, only `postgres` and `specmorrow` started. The checks from 5.1 gave the same results.
- 5.3, the local realm: in the recreated dev Keycloak, `specmorrow-admin` with `admin-client-dev-only` gets a client-credentials token.
  - That token lists the realm's users, and service accounts are not listed.
  - The same token gets 403 on `/admin/realms/master/users`.
  - The local `admin` user still gets `ADMIN`, `REVIEWER` and `USER`.
  - The backend itself was not started with the dev profile. Its token request is covered by `ListAccountsTest`.
- The account endpoints have no error mapping for a failed Keycloak call, so the exception propagates. In MockMvc the rejected-client test sees the `401 Unauthorized` cause, and a servlet container answers 500. This predates the change.
