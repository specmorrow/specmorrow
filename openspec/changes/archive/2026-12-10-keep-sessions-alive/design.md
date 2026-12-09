# Design

## Decisions

1. **Update the signal from the user manager's events.** The oidc client library already renews tokens with the refresh token. The app only has to copy the renewed user into the signal the API clients read, clear it when a renewal fails, and clear it when the user is unloaded.
2. **Renew on page load only when a refresh token exists.** An expired access token with no refresh token still means signed out; no silent redirect is attempted.
3. **Short access tokens, long realm sessions.** A 5-minute access token limits the damage of a leaked access token. The refresh token lifetime follows the realm session limits, which is why the realm values are long.
4. **The web client shortens, the MCP client inherits.** Keycloak lets a client session limit only shorten the realm limit. The realm is therefore set to the longest value (MCP), and `specmorrow-web` is capped at 8 hours idle and 24 hours at most.

## Risks / Trade-offs

- A long MCP session widens the window for a stolen refresh token. The realm values are the single place to shorten it.
- The browser sign-in session of the identity provider also follows the realm limits, so a web user may be signed in to the provider for longer than the app session lasts.
