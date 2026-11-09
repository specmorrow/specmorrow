---
sidebar_label: Frontend Authentication
---

# Frontend Authentication Specification

## Purpose

Defines Keycloak sign-in, sign-out, and browser session behavior for the Angular frontend.

## Requirements

### Requirement: Keycloak browser sign-in
The frontend SHALL authenticate users with the configured OpenID Connect authority and client ID using the authorization-code flow with PKCE, without embedding a client secret.

#### Scenario: Start sign-in
- **WHEN** a signed-out user activates the sign-in action
- **THEN** the browser is redirected to the configured identity provider for authentication

#### Scenario: Complete sign-in
- **WHEN** the identity provider redirects back with a valid authorization response
- **THEN** the frontend stores the resulting session for the current browser tab and displays the authenticated workspace landing page with the shared left menu

#### Scenario: Restore a session
- **WHEN** the frontend loads without an authorization response and a valid OIDC session exists
- **THEN** it restores the user and displays the authenticated workspace landing page

#### Scenario: Clean the callback URL
- **WHEN** the frontend processes an authorization response
- **THEN** it removes one-time OIDC response parameters while preserving unrelated query parameters, the URL fragment, and browser history state

#### Scenario: Sign-in failure
- **WHEN** authentication cannot be completed
- **THEN** the frontend remains signed out and displays an accessible error with a way to retry

### Requirement: Browser sign-out
The frontend SHALL allow an authenticated user to end the Keycloak session and clear the local OIDC session.

#### Scenario: Sign out
- **WHEN** a signed-in user activates sign out
- **THEN** the browser is redirected to the identity provider's logout endpoint and returns signed out to the configured post-logout URI

### Requirement: Runtime OIDC configuration
The frontend SHALL support runtime configuration of the identity provider authority and public client ID, with documented local defaults.

#### Scenario: Use configured identity provider
- **WHEN** runtime OIDC settings are supplied before the frontend starts
- **THEN** sign-in and sign-out use those settings and the current origin as the redirect origin
