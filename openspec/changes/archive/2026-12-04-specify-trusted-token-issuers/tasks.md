## 1. Spec

- [x] 1.1 Add the trusted-issuer requirement to `service-keycloak`

## 2. Tests

- [x] 2.1 `SecurityConfigurationTest`: realm roles become `ROLE_` authorities and the subject is the principal name
- [x] 2.2 `SecurityConfigurationTest`: no `realm_access`, or roles that are not a collection, give no authorities
- [x] 2.3 Trace the issuer scenarios to the existing `trustedIssuers` tests and the method-security scenario to the existing 403 integration tests
