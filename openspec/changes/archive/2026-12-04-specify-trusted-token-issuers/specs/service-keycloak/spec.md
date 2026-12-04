## ADDED Requirements

### Requirement: Production trusts a configured list of token issuers

In production the system SHALL accept a bearer token only when its `iss` claim equals one of the issuer URLs in `specmorrow.keycloak.issuer-uris`, set from the comma-separated
`KEYCLOAK_ISSUER_URIS`. A match SHALL be exact; a token from another realm or host SHALL be rejected. Signing keys SHALL come from the separately configured JWK-set location, so
the backend MAY reach Keycloak through an internal URL while browsers use the public one. Production SHALL NOT start without the issuer list. Other profiles MAY validate a single
configured issuer instead.

#### Scenario: A token from a second trusted issuer is accepted

- **WHEN** the issuer list holds the public Keycloak URL and a second host name, and a validly signed token carries the second issuer
- **THEN** the token passes issuer validation

#### Scenario: A token from an untrusted issuer is rejected

- **WHEN** a validly signed token carries an issuer that is not in the list
- **THEN** the request is not authenticated

#### Scenario: A token without an issuer is rejected

- **WHEN** a token has no `iss` claim
- **THEN** the request is not authenticated
