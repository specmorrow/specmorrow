## Context

The source deployment used Nginx for five things: serving the app with an `index.html` fallback, `no-store` on `index.html`, proxying `/api`, proxying Keycloak for a per-host issuer, and TLS. The app reads `window.__SPECMORROW_CONFIG__` (authority, client ID) and falls back to local defaults.

Applicable ADRs: sp-015 (OpenAPI first: `runtime-config.js` is not an API operation, so it stays out of the contract), sp-017, sp-022 (pinned Node and plugin versions), sp-023, sp-029 (the image needs `git`), sp-001/sp-003 (itests).

## Decisions

- **Resource handler with a fallback resolver**, not a catch-all controller. A `PathResourceResolver` returns `index.html` when a path is not found, is not under `api/`, and its last segment has no dot. A controller pattern cannot express "any depth without a dot", and a filter would also shadow API 404s. App routes (`/projects/<ref>/changes`, `/settings/...`) never contain a dot.
- **`Cache-Control: no-cache` on every static file.** Browsers revalidate with ETag and Last-Modified, so an upgrade shows at once. Long caching for hashed bundles is left out: it needs a second handler for a gain nobody has measured.
- **`/runtime-config.js` from a controller.** The values are JSON-encoded, so a configured value cannot break out of the script. The dev server proxies it to the backend, so dev and production read the same properties.
- **Security: `/api/**` authenticated, everything else permitted.** Only `info` and `health` are exposed as actuator endpoints, so nothing else is reachable without a token. A bearer token on a public path is still validated.
- **Node Gradle plugin** (`com.github.node-gradle.node` 7.1.0) downloads Node from `frontend/.nvmrc`, runs `npm ci` and `npm run build`; `processResources` copies the output into `static/`. Gradle's up-to-date checks skip the build when the frontend is unchanged.
- **No content security policy yet.** The app talks to a Keycloak origin known only at run time; a policy needs that origin and is a separate change. Spring Security's default headers (`X-Content-Type-Options`, `X-Frame-Options`) apply.

## Risks / Trade-offs

- `./gradlew check` now builds the frontend on a clean checkout (about 30 s).
- An app route that contains a dot would get a 404. None exists.
