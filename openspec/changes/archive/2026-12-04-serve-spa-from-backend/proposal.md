## Why

Specmorrow is to be released as open source. Today the Angular app is served by an Nginx image that bakes the Keycloak authority in at build time, so it cannot be published for others to run, and operators must run a second web server. One image that serves both the app and the API, configured by environment variables, makes Specmorrow runnable from a published release.

## What Changes

- The Gradle build builds the Angular app and packages it into the backend jar.
- The backend serves the app without a token, answers app routes with `index.html`, and makes browsers revalidate static files.
- The backend serves `/runtime-config.js` with the OIDC authority and client ID from its configuration; `index.html` loads it before the app starts.
- Only `/api/**` requires a token. This was already the specified boundary; the code required a token everywhere except health and info.
- A Jib-built image `specmorrow` replaces the Nginx image. Nginx, certbot and the TLS setup are removed.

## Capabilities

### New Capabilities

- `service-web-app`: serving the built app, app-route fallback, and caching.

### Modified Capabilities

- `frontend-authentication`: the runtime OIDC settings come from the backend.
- `service-keycloak`: the app shell and its files are public; unknown API paths stay 404.

## Impact

- Backend: `infra/configuration/web`, `SecurityConfiguration`, `application-{dev,prod}.yaml` (`specmorrow.keycloak.authority`).
- Frontend: `index.html` loads `runtime-config.js`; the dev server proxies it to the backend.
- Build: Node and Jib Gradle plugins; Maven Central moves from `settings.gradle` to `build.gradle`.
- ADR sp-036; amends sp-017.
