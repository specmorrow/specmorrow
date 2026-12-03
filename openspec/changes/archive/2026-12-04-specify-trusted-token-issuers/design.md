## Context

`SecurityConfiguration.trustedIssuerValidator` exists only when `specmorrow.keycloak.issuer-uris` is set. Spring Boot adds every `OAuth2TokenValidator<Jwt>` bean to the JWK-set decoder it builds from `spring.security.oauth2.resourceserver.jwt.jwk-set-uri`. Production sets `issuer-uris` from `KEYCLOAK_ISSUER_URIS` without a default and leaves `issuer-uri` unset; development and integration tests set the single `issuer-uri`.

Applicable ADRs: sp-001 and sp-003 (test layers), sp-017 (Keycloak resource server: an environment-configured issuer and realm-role mapping; a configured list refines it), sp-036 (the browser reaches Keycloak at its public URL; several issuers stay supported).

## Decisions

- **Specify the behaviour as it is.** The issuer must equal a configured URL exactly. Prefix or host matching would let any realm on a trusted host issue tokens.
- **Unit tests, not endpoint tests, for the role mapping.** The mapping is a pure function of the token. The endpoint-level effect of a role is already covered: requests without `ROLE_ADMIN` get 403 from `@PreAuthorize("hasRole('ADMIN')")` in `CreateProjectValidationTest`, `ListAccountsTest` and others, which also traces the method-security scenario.

## Risks / Trade-offs

- No test starts the production profile, so the missing-setting startup failure is checked only by the unresolved `${KEYCLOAK_ISSUER_URIS}` placeholder. The distribution stack was verified by hand with a token from the public issuer.
