# Tasks

## 1. Agreement

- [x] 1.1 Confirm scope with the user. Read sp-001, 003, 008, 015, 017, 022, 032 and 036.
- [x] 1.2 Draft ADR `sp-037` (drafted and accepted 2026-12-04) and get it accepted. It says that Specmorrow administers accounts through a service account scoped to its own realm, and that the distribution may use an existing Keycloak. It amends sp-017 and sp-036.
- [x] 1.3 Create `verification.md`. Map every scenario in both spec deltas to a named itest, unit test or Compose check.

## 2. Admin client

- [x] 2.1 In `KeycloakAdminProperties`, replace `username` and `password` with `clientId` and `clientSecret`. Update `application-dev.yaml` (defaults `specmorrow-admin` and `admin-client-dev-only`), `application-prod.yaml` (`KEYCLOAK_ADMIN_CLIENT_ID` defaulting to `specmorrow-admin`, and a required `KEYCLOAK_ADMIN_CLIENT_SECRET`) and `application-itest.yaml`.
- [x] 2.2 `KeycloakAdminClient.bearer()`: post `grant_type=client_credentials`, `client_id` and `client_secret` to `/realms/{realm}/protocol/openid-connect/token`.
- [x] 2.3 Move the token stubs to `/realms/specmorrow/protocol/openid-connect/token`. Prefer one shared fixture to the seven copies. The copies are in `CreateAccountTest`, `UpdateAccountTest`, `UpdateMyAccountTest`, `GetMyAccountTest`, `ListAccountsTest`, `DecisionImportITestFixture` and `MentionITestFixture`.
- [x] 2.4 Itests:
  - `ListAccountsTest`: the token request carries `client_credentials` and the configured client ID and secret, and nothing is sent to `/realms/master`.
  - `CreateAccountTest`: when the token endpoint returns 401, the call fails and no admin write is sent.

## 3. Realm imports

- [x] 3.1 `realm-specmorrow-prod.json`: add the `specmorrow-admin` client. It is confidential, has service accounts on, has every flow off, and its secret is `${KEYCLOAK_ADMIN_CLIENT_SECRET}`. Add its service-account user with `view-users`, `manage-users` and `view-realm`.
- [x] 3.2 `realm-specmorrow.json`: the same, with the secret `admin-client-dev-only`.

## 4. Distribution

- [x] 4.1 `infra/dist/compose.yaml`:
  - Add `profiles: [keycloak]` to `keycloak` and `keycloak-db`.
  - Add `required: false` to the `specmorrow` dependency on `keycloak`.
  - Set the `KEYCLOAK_*` environment from `.env`, following the design table.
  - Pass `KEYCLOAK_ADMIN_CLIENT_SECRET` to Keycloak for the import.
  - Stop passing `KEYCLOAK_ADMIN` and `KEYCLOAK_ADMIN_PASSWORD` to Specmorrow.
  - Find out whether `${VAR:?}` in an inactive service blocks startup. It does (Compose 5.1.2), so the bundled-only variables are optional (see the design).
- [x] 4.2 Add `scripts/check-dist-compose.sh`, which checks that `docker compose -f infra/dist/compose.yaml config` renders the expected values. Run it in the CI job `distribution`. Cover three cases:
  - the default `.env` (all four services)
  - no profile plus another realm (two services, and the URLs from the "another realm" scenario)
  - a missing `KEYCLOAK_ADMIN_CLIENT_SECRET` (fails, and names the variable)
- [x] 4.3 `infra/dist/.env.example`: add `COMPOSE_PROFILES=keycloak`, the new variables and their defaults. Mark which variables only the bundled Keycloak uses.
- [x] 4.4 `docs/production.md`: document both modes and the minimum Compose version 2.20. For an existing Keycloak, list what it needs:
  - the realm
  - the public PKCE client `specmorrow-web` with redirect URI, post-logout URI and web origin set to `SPECMORROW_URL`
  - the four realm roles
  - `realm_access.roles` in access tokens
  - the `specmorrow-admin` client and its three roles

  Add an upgrade note for pre-release stacks. Update the paragraph in `README.md`.

## 5. Verification

- [x] 5.1 Bundled stack, from an empty volume. Start it with the image built by `jibDockerBuild`. Sign in, create an account, then change its roles. Confirm in the Keycloak logs that no token is requested from `master`. If a role mapping is refused, add the missing role in 3.1 and 3.2 and in the specs.
- [x] 5.2 Existing Keycloak: run a separate Keycloak with a realm that is not `specmorrow`, set up by following `docs/production.md`. Start the stack without the profile, then repeat 5.1.
- [x] 5.3 Local dev: recreate the dev Keycloak container. Run the backend with the dev profile, and check that account management works.
- [x] 5.4 Run `openspec validate support-existing-keycloak --strict`, `./gradlew check`, `./gradlew integrationTest` and the Compose check. Record the results and the ADR compliance summary.
