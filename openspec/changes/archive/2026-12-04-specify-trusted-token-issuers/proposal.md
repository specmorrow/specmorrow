## Why

Production has accepted tokens from a configured list of issuers since the multi-issuer validator was added: `KEYCLOAK_ISSUER_URIS` lets browsers reach Keycloak under more than one host name. The `service-keycloak` specification still describes a single issuer, so the behaviour is untested against a requirement. The realm-role mapping scenarios were also not traced to any test: integration tests set `ROLE_` authorities directly and bypass the converter.

## What Changes

- `service-keycloak` specifies that production trusts the configured issuer list and fetches signing keys from a separately configured JWK-set location.
- Unit tests cover the `realm_access.roles` mapping: roles become `ROLE_` authorities, and a token without usable roles is authenticated without authorities.
- No code changes.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `service-keycloak`: production trusts a configured list of token issuers.

## Impact

- Spec: `openspec/specs/service-keycloak/spec.md`.
- Tests: `SecurityConfigurationTest`.
