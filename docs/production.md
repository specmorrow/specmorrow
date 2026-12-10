# Running Specmorrow in production

Specmorrow ships as one container image that serves the app and the API on port 8080 ([ADR sp-036](adr/sp-036-backend-serves-the-spa.md)). `infra/dist/compose.yaml` runs it with PostgreSQL and, by default, its own Keycloak. It can also use a Keycloak you already run ([ADR sp-037](adr/sp-037-realm-scoped-keycloak-administration.md)). The server needs Docker with Compose 2.20 or later; it does not need a JDK or Node.

## Before you start

You need two public HTTPS host names and a reverse proxy that terminates TLS, for example Caddy, Traefik or a cloud load balancer:

| Host name | Forward to | Variable |
| --- | --- | --- |
| The app, for example `https://specmorrow.example.com` | `127.0.0.1:${SPECMORROW_PORT}` (default 8080) | `SPECMORROW_URL` |
| Keycloak, for example `https://auth.example.com` | `127.0.0.1:${KEYCLOAK_PORT}` (default 8081) | `KEYCLOAK_URL` |

With an existing Keycloak, you only need the app's host name; `KEYCLOAK_URL` is your Keycloak's public URL.

The proxy must send `X-Forwarded-Proto`, `X-Forwarded-Host` and `X-Forwarded-For`. Both ports are published on `127.0.0.1` only. If your proxy runs in a container, attach it to the Compose network instead.

Specmorrow does not ship a web server or a TLS setup.

## Start

```sh
cp infra/dist/.env.example infra/dist/.env
# Fill in .env: SPECMORROW_VERSION, both URLs, the passwords and the secrets.
docker compose -f infra/dist/compose.yaml up -d
```

`.env` is ignored by Git. Use plain, unquoted `KEY=value` lines. Compose refuses to start while a required value is missing.

On the first start:
- Keycloak imports the `specmorrow` realm from `infra/dist/keycloak/realm-specmorrow-prod.json`. The import runs only on an empty Keycloak database. It creates:
  - The `specmorrow-web` client, which allows `SPECMORROW_URL` as redirect URI, post-logout URI and web origin. If you change `SPECMORROW_URL` later, update the client in the Keycloak admin console.
  - The `specmorrow-admin` client, with the secret `KEYCLOAK_ADMIN_CLIENT_SECRET`. Specmorrow uses it to manage accounts in this realm only.
- Specmorrow creates its database schema. Later releases migrate it when they start.

Sign in to the Keycloak admin console at `KEYCLOAK_URL` with `KEYCLOAK_ADMIN`. Create the first user in the `specmorrow` realm and give it the `USER` and `ADMIN` realm roles. That user can manage further accounts in Specmorrow under **Settings**.

## Use an existing Keycloak

Remove `COMPOSE_PROFILES=keycloak` from `.env`. Only PostgreSQL and Specmorrow start. Leave `KEYCLOAK_DB_PASSWORD`, `KEYCLOAK_ADMIN` and `KEYCLOAK_ADMIN_PASSWORD` empty, and set:

| Variable | Value |
| --- | --- |
| `KEYCLOAK_URL` | Your Keycloak's public URL, as browsers reach it |
| `KEYCLOAK_INTERNAL_URL` | The URL Specmorrow's container reaches Keycloak at. Often the same as `KEYCLOAK_URL` |
| `KEYCLOAK_REALM` | The realm, if it is not `specmorrow` |
| `KEYCLOAK_CLIENT_ID`, `KEYCLOAK_ADMIN_CLIENT_ID` | The client IDs, if they are not `specmorrow-web` and `specmorrow-admin` |
| `KEYCLOAK_AUDIENCE` | The audience your mapper adds, if it is not `specmorrow-api` |
| `KEYCLOAK_ADMIN_CLIENT_SECRET` | The admin client's secret, from its **Credentials** tab |

The realm needs:
- The realm roles `USER`, `REVIEWER`, `EXTERNAL_REVIEWER` and `ADMIN`.
- A public OpenID Connect client (`specmorrow-web`) with the standard flow and PKCE method `S256`. Set `SPECMORROW_URL/*` as redirect URI and post-logout redirect URI, and `SPECMORROW_URL` as web origin.
- Realm roles in access tokens as `realm_access.roles`. Keycloak's default `roles` client scope adds this claim.
- An **Audience** mapper on `specmorrow-web` that adds the included custom audience `specmorrow-api` to the access token. Specmorrow rejects tokens without it.
- A confidential client (`specmorrow-admin`) with client authentication and **Service account roles** on, and every other flow off. Give its service account the `realm-management` client roles `view-users`, `manage-users` and `view-realm`, and nothing else.

`infra/dist/keycloak/realm-specmorrow-prod.json` contains both clients and the roles. You can import it as a new realm, after replacing `${SPECMORROW_URL}` and `${KEYCLOAK_ADMIN_CLIENT_SECRET}` in it.

Specmorrow does not need a Keycloak administrator account. Its admin client can only manage users in its own realm.

## Configuration

The Compose file sets everything the app needs from `.env`:

| Variable | Purpose |
| --- | --- |
| `SPECMORROW_IMAGE`, `SPECMORROW_VERSION` | The image and release tag to run. Pin a tag, not `latest` |
| `SPECMORROW_URL`, `KEYCLOAK_URL` | Public URLs, without a trailing slash |
| `COMPOSE_PROFILES` | `keycloak` runs the bundled Keycloak. Leave it out to use an existing one |
| `POSTGRES_PASSWORD` | Database password |
| `KEYCLOAK_ADMIN_CLIENT_SECRET` | Secret of the `specmorrow-admin` client. Specmorrow uses it to manage accounts |
| `KEYCLOAK_DB_PASSWORD` | Bundled Keycloak only. Its database password |
| `KEYCLOAK_ADMIN`, `KEYCLOAK_ADMIN_PASSWORD` | Bundled Keycloak only. Its bootstrap admin for the admin console. Specmorrow does not receive them |
| `KEYCLOAK_INTERNAL_URL`, `KEYCLOAK_REALM`, `KEYCLOAK_CLIENT_ID`, `KEYCLOAK_ADMIN_CLIENT_ID` | Existing Keycloak only. See [Use an existing Keycloak](#use-an-existing-keycloak) |
| `PROJECT_IDEMPOTENCY_PEPPER` | A stable random secret. Changing it invalidates stored idempotency keys |
| `SPECMORROW_GIT_CACHE_MAX_TOTAL_SIZE` | Size limit of the Git source cache (default `2GB`) |
| `GITHUB_APP_ID`, `GITHUB_APP_PRIVATE_KEY` | Optional GitHub App for importing repositories. See [GitHub OpenSpec connections](github-openspec.md) |
| `KEYCLOAK_AUDIENCE` | Optional. The audience every access token must carry (default `specmorrow-api`). Add the matching Audience mapper to each client first |
| `KEYCLOAK_ISSUER_URIS` | Optional. Comma-separated trusted token issuers, when browsers also reach Keycloak under another host name. Defaults to `KEYCLOAK_URL/realms/KEYCLOAK_REALM` |

The app reads its sign-in settings from `/runtime-config.js`, which the backend serves from `KEYCLOAK_URL`. The browser goes to Keycloak directly. The backend reaches PostgreSQL inside the Compose network, and Keycloak at `KEYCLOAK_INTERNAL_URL` (by default the bundled Keycloak inside the network).

The container runs as user `10001` on a distroless Java 25 runtime: it has no shell or package manager, so `docker exec ... sh` does not work. Use the logs, or run a separate debug image, to investigate. Native Git is included for repository imports. The Git source cache lives in the `git-cache` volume.

## Upgrade and roll back

Set `SPECMORROW_VERSION` in `.env` to the new release, then:

```sh
docker compose -f infra/dist/compose.yaml pull
docker compose -f infra/dist/compose.yaml up -d
```

If your stack ran a build from before the `specmorrow-admin` client existed, its realm was imported without the client. Add the client as described in [Use an existing Keycloak](#use-an-existing-keycloak) and set `KEYCLOAK_ADMIN_CLIENT_SECRET`, or remove the `keycloak-postgres` volume to import the realm again. Removing the volume deletes every Keycloak user.

**Token audience.** Releases that validate the audience reject every token without it, in the web app and for `/mcp`. A realm imported before this release lacks the mapper, because the import runs only once. Before you upgrade, add an **Audience** mapper (included custom audience `specmorrow-api`, added to the access token) to `specmorrow-web`. For `/mcp`, also create the public client `specmorrow-mcp` (standard flow, PKCE `S256`, loopback redirect URIs) with the same mapper; `infra/dist/keycloak/realm-specmorrow-prod.json` shows both. Then upgrade. Users sign in again to get a token with the audience.

**Session lifetimes.** The bundled realm issues 5-minute access tokens and keeps sessions for 30 days idle and 90 days at most; `specmorrow-web` caps its own sessions at 8 hours idle and 24 hours. The realm import runs only once, so set the same values in an existing realm: **Realm settings → Tokens** (access token lifespan 5 minutes), **Realm settings → Sessions** (SSO session idle 30 days, max 90 days), and **Clients → `specmorrow-web` → Advanced → Advanced settings** (client session idle 8 hours, max 24 hours). A client can only shorten the realm limits, so raise the realm first.

**Change proposals.** The `propose_change` MCP tool opens pull requests through the project's GitHub App. Update the App's permissions to **Contents: read and write** and **Pull requests: read and write**, and have the owner of each installation accept them. Until then proposals for that project are refused and everything else works. See [GitHub OpenSpec connections](github-openspec.md#change-proposals).

Schema changes are additive, so you can roll back by setting the previous version and running the same two commands. Browsers revalidate the app on every load, so they pick up the new version at once.

## Back up

Back up the `postgres` volume and, with the bundled Keycloak, the `keycloak-postgres` volume, for example with `pg_dump` in each database container. The `git-cache` volume needs no backup; Specmorrow fetches it again.

## Build your own image

```sh
docker build -t specmorrow-base infra/backend-base
./gradlew jibDockerBuild   # ghcr.io/specmorrow/specmorrow:latest and :<commit sha> in the local Docker daemon
```

The base image is a multi-stage build: Git comes from a pinned Debian 13 builder, and the runtime stage is a digest-pinned distroless image. To check the result, run `infra/backend-base/smoke-test.sh ghcr.io/specmorrow/specmorrow:latest`; CI runs the same check before it publishes.

Then set `SPECMORROW_VERSION=latest` in `.env`. The build needs JDK 25; the Gradle build downloads Node itself.
