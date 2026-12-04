# ADR sp-037: Keycloak is administered through a realm-scoped service account, and the distribution may use an existing Keycloak

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-12-04

Technical Story: [support-existing-keycloak](../../openspec/changes/archive/2026-12-04-support-existing-keycloak/proposal.md)

## Context and Problem Statement

Specmorrow manages accounts and resolves actor names (sp-032) through the Keycloak admin API. It got its admin token with a password grant on `admin-cli` in the `master` realm, using the bootstrap administrator's credentials. That token can administer every realm. The distribution (sp-036) also always started its own Keycloak, and fixed its internal URL and realm name. How can an operator run Specmorrow against a Keycloak they already have, without giving it more access than it needs?

## Decision Drivers

* Least privilege: Specmorrow administers only its own realm.
* No person's password in Specmorrow's configuration.
* The default install stays one command with a bundled Keycloak.
* One configuration surface: environment variables (sp-036).

## Considered Options

* A confidential client with a service account in the app realm (client credentials grant).
* Keep the `master` password grant, and make the user and realm configurable.
* Support both grants, chosen by configuration.

## Decision Outcome

Chosen option: "A confidential client with a service account in the app realm", because it scopes the token to Specmorrow's realm, holds no person's password, and is the standard Keycloak pattern for machine-to-machine admin access.

1. The backend SHALL get its admin API token with `grant_type=client_credentials` from the token endpoint of the configured realm, using `specmorrow.keycloak.admin.client-id` and `client-secret`. It SHALL NOT use the `master` realm or a user's password.
2. The admin client's service account SHALL hold only the `realm-management` roles that account management needs: `view-users`, `manage-users` and `view-realm`. A new admin API call that needs another role SHALL amend this list.
3. The production and local realm imports SHALL provide this client as `specmorrow-admin`. The production secret comes from `KEYCLOAK_ADMIN_CLIENT_SECRET`.
4. The distribution SHALL keep its bundled Keycloak in the Compose profile `keycloak`, and SHALL activate the profile in `infra/dist/.env.example`. Without the profile, Specmorrow SHALL run against the Keycloak named by `KEYCLOAK_URL`, `KEYCLOAK_INTERNAL_URL` and `KEYCLOAK_REALM`.
5. Specmorrow SHALL NOT receive the bundled Keycloak's bootstrap administrator credentials.

### Positive Consequences

* A team can run Specmorrow on a shared Keycloak by creating one realm with two clients.
* The admin secret can be rotated in Keycloak without touching a person's account.

### Negative Consequences

* A realm set up by hand needs the `specmorrow-admin` client. The realm import only creates it in an empty Keycloak database.
* The admin token is still fetched for every admin call. Caching it is a separate change.

## Pros and Cons of the Options

### Keep the `master` password grant, configurable

* Good, because no new client is needed.
* Bad, because the token administers every realm, and a person's password sits in Specmorrow's configuration.

### Support both grants

* Good, because a pre-release install keeps working without changes.
* Bad, because there are two code paths and two sets of documentation, and the broad grant stays available. No release has shipped.

## Links

* Amends [sp-017](sp-017-keycloak-resource-server.md): how the admin API is reached.
* Amends [sp-036](sp-036-backend-serves-the-spa.md): the distribution's Keycloak is optional.
* Used by [sp-032](sp-032-actor-names-resolved-from-keycloak.md): actor names are read through the same client.
