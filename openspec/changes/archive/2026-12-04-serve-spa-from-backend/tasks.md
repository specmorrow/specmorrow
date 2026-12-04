## 1. Build

- [x] 1.1 Add the Node plugin pinned to 7.1.0 with Node from `frontend/.nvmrc`; `buildFrontend` runs `npm ci` and `npm run build`
- [x] 1.2 Copy the build output into `static/` in `processResources`
- [x] 1.3 Move Maven Central to `build.gradle` (the plugin's Node repository disables settings repositories)

## 2. Backend

- [x] 2.1 `WebAppConfiguration`: resource handler for `classpath:/static/` with `no-cache` and the app-shell fallback
- [x] 2.2 `RuntimeConfigController`: `/runtime-config.js` from `specmorrow.keycloak.authority` and `client-id`
- [x] 2.3 `SecurityConfiguration`: `/api/**` authenticated, everything else permitted
- [x] 2.4 `specmorrow.keycloak.authority` in dev (local Keycloak default), prod (`KEYCLOAK_AUTHORITY`, required) and itest

## 3. Frontend

- [x] 3.1 `index.html` loads `runtime-config.js` before the bundles
- [x] 3.2 The dev server proxies `/runtime-config.js` to the backend

## 4. Tests

- [x] 4.1 `WebAppTest`: root, `index.html`, app route, asset, missing file, anonymous API 401, unknown API 404, runtime config
- [x] 4.2 `HealthTest`: a non-exposed actuator path gets the app shell, not actuator data

## 5. Docs

- [x] 5.1 ADR sp-036

## 6. Distribution

- [x] 6.1 Jib plugin 3.5.5: image `specmorrow` on `specmorrow-base`, user `10001`, port 8080
- [x] 6.2 `infra/backend-base/Dockerfile`: pinned Temurin JRE and `git`, non-root user owning the Git cache directory
- [x] 6.3 `infra/dist/compose.yaml` with PostgreSQL, Keycloak and the published image; no Nginx or certbot; Liquibase on start
- [x] 6.4 `infra/dist/keycloak/realm-specmorrow-prod.json`: redirect URIs and web origin from `SPECMORROW_URL`, no password grant
- [x] 6.5 `infra/dist/.env.example`, `docs/production.md`
- [x] 6.6 Release workflow: push `ghcr.io/<owner>/specmorrow:<version>` on a `v*` tag
- [x] 6.7 Verified the stack locally: app shell, runtime config, API 401, token from the public issuer, Keycloak admin calls
