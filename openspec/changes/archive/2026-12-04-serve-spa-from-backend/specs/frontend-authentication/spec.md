## MODIFIED Requirements

### Requirement: Runtime OIDC configuration
The frontend SHALL support runtime configuration of the identity provider authority and public client ID, with documented local defaults. The backend SHALL serve the settings as `/runtime-config.js`, which sets `window.__SPECMORROW_CONFIG__` from `specmorrow.keycloak.authority` and `specmorrow.keycloak.client-id`, and `index.html` SHALL load it before the app starts. The values SHALL be JSON-encoded.

#### Scenario: Use configured identity provider
- **WHEN** runtime OIDC settings are supplied before the frontend starts
- **THEN** sign-in and sign-out use those settings and the current origin as the redirect origin

#### Scenario: The backend serves the settings
- **WHEN** an anonymous browser requests `/runtime-config.js`
- **THEN** the backend responds with a script that sets `window.__SPECMORROW_CONFIG__` to the configured authority and client ID
