# ADR sp-036: The backend serves the Angular app, and one image is the distributable

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-12-04

Technical Story: [serve-spa-from-backend](../../openspec/changes/archive/2026-12-04-serve-spa-from-backend/proposal.md)

## Context and Problem Statement

The Angular app (sp-023) and the Spring backend were built and deployed separately. An Nginx image served the app, proxied `/api` and Keycloak, and terminated TLS. That image baked the Keycloak authority in at build time, so it could not be published for others to run. Operators also had to run and configure a second web server. How should Specmorrow ship as an open-source product that anyone can run from a published image?

## Decision Drivers

* One published, versioned artifact that runs anywhere, configured only by environment variables.
* No web server to configure besides the operator's own TLS proxy.
* The API keeps its authentication boundary (sp-017).
* The frontend dev loop (`npm run dev`) stays as it is.

## Considered Options

* The backend serves the built app from its jar; one image built with Jib.
* Keep a separate Nginx image, with runtime configuration added to it.
* Two images: the backend, and a static-file image for the app.

## Decision Outcome

Chosen option: "The backend serves the built app from its jar", because it gives one image with one configuration surface, and the operator's proxy only has to forward to one port.

1. The Gradle build SHALL build the app with the pinned Node version (sp-022) and package it into the jar under `static/`.
2. The backend SHALL serve the app without authentication. A request for a path that is not under `/api` and whose last segment has no dot SHALL receive `index.html`. Static responses SHALL carry `Cache-Control: no-cache`, so browsers revalidate after an upgrade.
3. `/api/**` SHALL stay authenticated. An unknown API path SHALL return 404, never the app.
4. The backend SHALL serve `/runtime-config.js` from `specmorrow.keycloak.authority` and `specmorrow.keycloak.client-id`. The app reads it before it starts.
5. Jib SHALL build the image `ghcr.io/specmorrow/specmorrow` on the base image `specmorrow-base` from `infra/backend-base`, which adds the `git` CLI (sp-029). A workflow SHALL publish it to the GitHub Container Registry on every push to `main` and on a version tag.
6. Specmorrow SHALL NOT ship a web server, a TLS setup or a Keycloak proxy. The browser reaches Keycloak at its own public URL.

### Positive Consequences

* Operators pull one image and run it with PostgreSQL and Keycloak. Upgrading is pulling a new tag.
* The app and the API always come from the same commit.

### Negative Consequences

* The jar build needs Node; the Gradle Node plugin downloads it, so CI needs no Node install.
* Static files are revalidated on every load instead of cached for long. Hashed bundles could be cached longer later.
* Serving a LAN host name with its own Keycloak issuer now needs the operator's proxy; Specmorrow still accepts several issuers (`KEYCLOAK_ISSUER_URIS`).
* The distribution Compose file migrates the schema when the app starts, not in an init container as sp-016 asks, because the `init` profile does not exit by itself yet.

## Pros and Cons of the Options

### Separate Nginx image with runtime configuration

* Good, because static files are served by a dedicated web server.
* Bad, because there are two images to version, publish and keep in step, and an Nginx configuration to maintain.

### Backend image plus a static-file image

* Good, because the app can be deployed without restarting the backend.
* Bad, because the operator must route `/api` and the app to different containers.

## Links

* Amends [sp-017](sp-017-keycloak-resource-server.md): only `/api/**` requires a token.
* Builds on [sp-023](sp-023-frontend-design-system-foundation.md) and [sp-029](sp-029-git-backed-source-acquisition.md).
* Amended by [sp-037: Keycloak is administered through a realm-scoped service account, and the distribution may use an existing Keycloak](sp-037-realm-scoped-keycloak-administration.md) (the bundled Keycloak is optional)
* Deviates from [sp-016](sp-016-liquibase-postgresql.md) in the distribution Compose file (see Negative Consequences).
