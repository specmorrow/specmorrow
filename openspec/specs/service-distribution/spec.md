---
sidebar_label: Service Distribution
---

# Service Distribution Specification

## Purpose

How operators run the published Specmorrow image with `infra/dist/compose.yaml`, with the bundled Keycloak or with a Keycloak they already run.

## Requirements

### Requirement: The distribution can run its own Keycloak or use an existing one

`infra/dist/compose.yaml` SHALL put the bundled Keycloak and its database in the Compose profile `keycloak`. With the profile active, Specmorrow SHALL wait until the bundled Keycloak is healthy. With the profile inactive, only PostgreSQL and Specmorrow SHALL start, and Specmorrow SHALL NOT wait for a Keycloak container. `infra/dist/.env.example` SHALL activate the profile.

#### Scenario: The default install runs the bundled Keycloak

- **WHEN** an operator starts the stack with `.env` copied from `infra/dist/.env.example`
- **THEN** PostgreSQL, Keycloak, the Keycloak database and Specmorrow start
- **AND** Specmorrow starts only after Keycloak is healthy

#### Scenario: An existing Keycloak needs no Keycloak container

- **WHEN** an operator starts the stack without the `keycloak` profile
- **THEN** only PostgreSQL and Specmorrow start, and Specmorrow does not wait for a Keycloak service

### Requirement: The distribution configures Keycloak from the environment

The distribution SHALL derive every Keycloak setting of Specmorrow from `.env`:
- the authority and the default trusted issuer, from `KEYCLOAK_URL` and `KEYCLOAK_REALM`
- the JWK-set URI and the admin base URL, from `KEYCLOAK_INTERNAL_URL` and `KEYCLOAK_REALM`
- the admin realm, from `KEYCLOAK_REALM`
- the browser client ID, from `KEYCLOAK_CLIENT_ID`
- the admin client, from `KEYCLOAK_ADMIN_CLIENT_ID` and `KEYCLOAK_ADMIN_CLIENT_SECRET`

`KEYCLOAK_INTERNAL_URL` SHALL default to the bundled Keycloak. `KEYCLOAK_REALM` SHALL default to `specmorrow`. `KEYCLOAK_CLIENT_ID` SHALL default to `specmorrow-web`. `KEYCLOAK_ADMIN_CLIENT_ID` SHALL default to `specmorrow-admin`. `KEYCLOAK_URL` and `KEYCLOAK_ADMIN_CLIENT_SECRET` SHALL be required. Specmorrow SHALL NOT receive the bundled Keycloak's bootstrap administrator credentials.

#### Scenario: An existing Keycloak in another realm

- **WHEN** `.env` sets `KEYCLOAK_URL=https://sso.example.com`, `KEYCLOAK_INTERNAL_URL=https://sso.example.com` and `KEYCLOAK_REALM=engineering`
- **THEN** Specmorrow receives the authority and issuer `https://sso.example.com/realms/engineering`, the JWK-set URI `https://sso.example.com/realms/engineering/protocol/openid-connect/certs`, the admin base URL `https://sso.example.com` and the admin realm `engineering`

#### Scenario: The bundled defaults

- **WHEN** `.env` sets only `KEYCLOAK_URL=https://auth.example.com` among the Keycloak locations
- **THEN** Specmorrow receives the authority and issuer `https://auth.example.com/realms/specmorrow`, the JWK-set URI `http://keycloak:8080/realms/specmorrow/protocol/openid-connect/certs`, the admin base URL `http://keycloak:8080`, the client ID `specmorrow-web` and the admin client ID `specmorrow-admin`

#### Scenario: The admin client secret is required

- **WHEN** `.env` does not set `KEYCLOAK_ADMIN_CLIENT_SECRET`
- **THEN** Compose refuses to start the stack and names the missing variable

### Requirement: The bundled realm provides the admin client

The production realm import SHALL provide the confidential client `specmorrow-admin` with service accounts enabled and every user-facing flow disabled. Its secret SHALL be `KEYCLOAK_ADMIN_CLIENT_SECRET`. Its service account SHALL hold only the `realm-management` roles `view-users`, `manage-users` and `view-realm`.

#### Scenario: Specmorrow manages accounts in the bundled Keycloak

- **WHEN** the default stack has started for the first time and an administrator creates an account and later changes its roles in Specmorrow
- **THEN** both calls succeed with a token issued to `specmorrow-admin` by the `specmorrow` realm

#### Scenario: The admin client cannot sign in users

- **WHEN** a browser starts an authorization-code flow with the client `specmorrow-admin`
- **THEN** Keycloak refuses the request

### Requirement: Successful main merges produce a versioned release

Before a change can be merged to the main branch, its release version and changelog section SHALL be present and reviewable. After a successful merge, Specmorrow SHALL publish the moving application image, tag the tested source, publish an image under that version, and create a GitHub Release for the tag. Publication SHALL proceed only after the build checks succeed.

#### Scenario: A successful merge is released

- **WHEN** a change is merged to the main branch and all build checks pass
- **THEN** the moving application image is published
- **AND** the reviewed release version and changelog section are present on the tagged commit
- **AND** the image for that tag and a matching GitHub Release are published

#### Scenario: Build checks fail

- **WHEN** a change is merged to the main branch and a build check fails
- **THEN** no new version tag or GitHub Release is created for that change

#### Scenario: Release metadata is missing or reused

- **WHEN** a pull request lacks a changelog section for its version or reuses a released version
- **THEN** its build checks fail before the change can be merged

#### Scenario: Tag image publication fails

- **WHEN** a version tag exists but its image publication fails
- **THEN** no GitHub Release is created until that image is published successfully

### Requirement: The published application image uses a minimal runtime

The published Specmorrow application image SHALL run as an unprivileged user on a distroless Java runtime without a shell or package manager.

#### Scenario: An operator starts the published image

- **WHEN** an operator starts the published application image with the required configuration
- **THEN** the application starts as an unprivileged user and serves the app and API
- **AND** the runtime image contains no shell or package manager

### Requirement: The minimal runtime retains Git source access

The published application image SHALL provide native Git and HTTPS trust material so repository imports can use the private Git cache.

#### Scenario: An authorized repository is imported

- **WHEN** an authorized project imports a repository from GitHub using the published application image
- **THEN** the application fetches it over HTTPS into its writable private cache and reads the selected commit
