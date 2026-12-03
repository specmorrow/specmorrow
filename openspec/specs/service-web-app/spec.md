---
sidebar_label: Service Web App
---

# Service Web App Specification

## Purpose

How the backend serves the built Angular app: the app shell and its files, the fallback for app routes, and caching (ADR sp-036).

## Requirements

### Requirement: The backend serves the built app
The backend SHALL serve the built Angular app from its own jar, without authentication. A request for the root SHALL receive the app's `index.html`. A request for a built file SHALL receive that file.

#### Scenario: The root serves the app
- **WHEN** an anonymous browser requests `/`
- **THEN** the backend responds with the app's `index.html`

#### Scenario: A built file is served
- **WHEN** an anonymous browser requests a file of the built app, such as `/logo.png`
- **THEN** the backend responds with that file and its content type

### Requirement: App routes fall back to the app shell
A GET request whose path is not under `/api`, does not match a built file, and whose last path segment contains no dot SHALL receive `index.html`, so the app can handle the route. A request for a missing file (its last segment contains a dot) SHALL return not found.

#### Scenario: A deep link opens the app
- **WHEN** a browser requests `/projects/PRJ-0001/changes`
- **THEN** the backend responds with `index.html`

#### Scenario: A missing file is not found
- **WHEN** a browser requests `/main-MISSING.js`
- **THEN** the backend responds with 404

#### Scenario: An unknown API path is not the app
- **WHEN** an authenticated caller requests an unknown path under `/api`
- **THEN** the backend responds with 404, not with `index.html`

### Requirement: Browsers revalidate the app after an upgrade
Static responses and `/runtime-config.js` SHALL carry `Cache-Control: no-cache`, so a browser revalidates them and loads a new version as soon as it is deployed.

#### Scenario: The app shell must be revalidated
- **WHEN** a browser requests `index.html`
- **THEN** the response carries `Cache-Control` with `no-cache`

