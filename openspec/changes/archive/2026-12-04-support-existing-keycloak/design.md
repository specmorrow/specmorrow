## Context

Today the backend's Keycloak settings come from `application-prod.yaml`: authority, issuer list, JWK-set URI, admin base URL, admin realm, username and password. `infra/dist/compose.yaml` sets them all to point at its own `keycloak` service, and `specmorrow` depends on that service being healthy. `KeycloakAdminClient.bearer()` posts `grant_type=password` with `client_id=admin-cli` to `/realms/master/protocol/openid-connect/token` before every admin call.

The admin API calls in use are: list, read, create and update users; read a user's realm role mappings; read a realm role; add and remove realm role mappings; and reset a password.

Applicable ADRs:
- sp-017: Keycloak OIDC, resource server, managed roles.
- sp-036: one image, configured by environment, with no Keycloak proxy.
- sp-022: pinned versions; the Keycloak image stays pinned.
- sp-001, sp-003, sp-008: itest layout, named request helpers, fixtures.
- sp-032: actor names are read through the same admin client.
- sp-015: no OpenAPI change.

## Decisions

### Client credentials in the app realm

The backend asks for its admin token with `grant_type=client_credentials` at `{base-url}/realms/{realm}/protocol/openid-connect/token`. It sends the `client-id` and `client-secret` properties as form fields (`client_secret_post`).

The client's service account holds these `realm-management` client roles:
- `view-users` and `manage-users`: users and their role mappings.
- `view-realm`: reading a realm role by name.

**Why not keep the `master` password grant as an option?** It is the reason a shared Keycloak cannot be used. The token can administer every realm, and the credentials belong to a person. One mode is less code and less documentation, and no release has shipped yet. With client credentials, there is no user password in Specmorrow's configuration, and the secret can be rotated in the client.

**Why one service-account client, not a token exchange or a user in the app realm?** It is the standard Keycloak pattern for machine-to-machine admin access. It needs no extra flow, and its scope is the app realm only.

### The bundled Keycloak is a Compose profile

`keycloak` and `keycloak-db` get `profiles: [keycloak]`. `specmorrow` keeps `depends_on: keycloak` with `condition: service_healthy` and adds `required: false`. With the profile on, the app still waits for Keycloak. With the profile off, Compose skips the dependency. `infra/dist/.env.example` sets `COMPOSE_PROFILES=keycloak`, so a fresh install behaves as before.

**Why a profile, not a second Compose file?** The command (`docker compose -f infra/dist/compose.yaml up -d`) and the single file stay the same. The operator switches modes in `.env` only. `required: false` needs Compose 2.20 or later; the docs say so.

### Keycloak locations come from `.env`

| `.env` | Default | Feeds |
| --- | --- | --- |
| `KEYCLOAK_URL` | required | `KEYCLOAK_AUTHORITY` and the default issuer: `${KEYCLOAK_URL}/realms/${KEYCLOAK_REALM}` |
| `KEYCLOAK_INTERNAL_URL` | `http://keycloak:8080` | `KEYCLOAK_JWK_SET_URI`, `KEYCLOAK_ADMIN_BASE_URL` |
| `KEYCLOAK_REALM` | `specmorrow` | the authority, the issuer, the JWK-set path, `KEYCLOAK_ADMIN_REALM` |
| `KEYCLOAK_CLIENT_ID` | `specmorrow-web` | `KEYCLOAK_CLIENT_ID` |
| `KEYCLOAK_ADMIN_CLIENT_ID` | `specmorrow-admin` | `KEYCLOAK_ADMIN_CLIENT_ID` |
| `KEYCLOAK_ADMIN_CLIENT_SECRET` | required | `KEYCLOAK_ADMIN_CLIENT_SECRET`, and the bundled realm import |

With an existing Keycloak, the operator sets `KEYCLOAK_INTERNAL_URL` to a URL the container can reach. That is often the same as `KEYCLOAK_URL`. The issuer is still checked against `KEYCLOAK_URL`, so tokens fetched by browsers validate. The bundled import always creates the realm `specmorrow`, so `KEYCLOAK_REALM` only matters with an existing Keycloak. The docs say so.

### Variables that only the bundled Keycloak needs

`KEYCLOAK_ADMIN`, `KEYCLOAK_ADMIN_PASSWORD` and `KEYCLOAK_DB_PASSWORD` are used only by the profiled services. Specmorrow no longer reads them. With the profile off, they may be left empty.

Compose checks `${VAR:?}` in inactive services too (verified with Compose 5.1.2), so these three are `${VAR:-}`. With the bundled Keycloak and an empty `KEYCLOAK_DB_PASSWORD`, the Keycloak database refuses to initialise, which is a clear failure. An empty bootstrap admin only leaves the admin console without a login. `infra/dist/.env.example` fills in all three, and the docs mark them as needed with the bundled Keycloak.

### Realm imports

Both realm files add a confidential client `specmorrow-admin` with these settings:
- `serviceAccountsEnabled: true`
- standard, implicit and direct-access flows off
- `secret: "${KEYCLOAK_ADMIN_CLIENT_SECRET}"`, or a fixed `admin-client-dev-only` in the local realm

The realm files also add a service-account user, `service-account-specmorrow-admin`, with `serviceAccountClientId` and the three `realm-management` client roles. Keycloak substitutes the secret from its environment at import, the same way it substitutes `SPECMORROW_URL` today.

The local `compose.yaml` keeps the bootstrap admin for the admin console. `start-dev` keeps its data in the container, so recreating the container imports the new realm.

## Risks / Trade-offs

- **A token from an existing Keycloak lacks `realm_access.roles`.** Keycloak's default `roles` client scope adds the claim, and the docs list it as a requirement. Without it, users sign in but get no roles (`service-keycloak`, "A token without realm roles is still authenticated").
- **The role mapping may need more than `manage-users` on some Keycloak versions.** The bundled-stack check in task 4.2 creates an account and changes its roles against Keycloak 26.3.5, and adds a role if one is missing.
- **Operators who ran a pre-release stack** must create the `specmorrow-admin` client by hand, or recreate the Keycloak database. The upgrade note in `docs/production.md` says this.
