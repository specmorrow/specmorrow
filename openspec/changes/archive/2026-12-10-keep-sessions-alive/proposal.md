# Proposal

## Why

Users are signed out again and again. The web app keeps the signed-in user in memory, and when the identity provider renews an access token the app never picks up the new one, so every request keeps sending the expired token. A page reload with an expired access token also drops the session although a refresh token is still available. On the server side, the realm's default session idle time (30 minutes) is shorter than the access token lifetime (1 hour), so the refresh token is already dead when the renewal runs. MCP clients such as Claude Code hit the same session limits and must sign in again each time.

## What Changes

- The web app updates its signed-in user whenever the access token is renewed, ends the session when a renewal fails, and renews an expired access token on page load when a refresh token is present.
- The bundled realm issues short-lived access tokens (5 minutes) and keeps sessions for 30 days idle and 90 days at most, so MCP clients can stay signed in.
- The web client caps its own sessions at 8 hours idle and 24 hours at most, so the web app keeps a short session.
- Realms that were imported earlier get the same values by hand; the production guide says how.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `service-keycloak`: sessions are renewed without a new sign-in, with session limits per client type.

## Impact

- `frontend/src/app/core/auth/authentication.ts`, `infra/dist/keycloak/realm-specmorrow-prod.json`, `docs/production.md`, `CHANGELOG.md`.
- A 30-day refresh token on a public loopback client lasts long. A stolen token gives that long an access window; shorten the realm values if that is too long.
- The realm file is only read on first import. A running Keycloak needs the values set in its admin console.
