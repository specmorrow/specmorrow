---
sidebar_label: Account Management
---

# Account Management Specification

## Purpose

Administrator account lifecycle management backed by Keycloak.

## Requirements

### Requirement: `SP-UA-0001` Administrators can read managed accounts
The system SHALL allow users with the ADMIN role to retrieve managed Keycloak accounts, including `accountId`, username, email, first and last name, enabled state, and managed roles. The system SHALL NOT return credentials. The Keycloak identifier SHALL be exposed as `accountId`, not `id`.

#### Scenario: Administrator lists accounts
- **WHEN** an authenticated ADMIN requests the account collection
- **THEN** the system returns account details sourced from Keycloak without passwords

#### Scenario: Non-administrator lists accounts
- **WHEN** an authenticated user without ADMIN requests the account collection
- **THEN** the system rejects the request as forbidden

### Requirement: `SP-UA-0002` Administrators can create accounts
The system SHALL allow ADMIN users to create Keycloak accounts with a unique username, email, first and last name, initial password, and at least one managed role. Created accounts SHALL be enabled and SHALL receive the USER role. Assigning ADMIN SHALL also ensure REVIEWER is assigned.

#### Scenario: Administrator creates a valid account
- **WHEN** an ADMIN submits valid account details and a password of at least eight characters
- **THEN** the system creates an enabled Keycloak account, assigns the requested managed roles plus required implied roles, and returns the account without its password

#### Scenario: Invalid or duplicate account is submitted
- **WHEN** an ADMIN submits an invalid account or a username already in use
- **THEN** the system rejects the request with a validation or conflict response and creates no account

### Requirement: `SP-UA-0003` Administrators can update accounts and access
The system SHALL allow ADMIN users to update an account's email, first name, last name, managed roles, enabled state, and optionally its password, except an administrator SHALL NOT disable the account identified by their authenticated token. Username SHALL remain immutable. Passwords SHALL never be returned. Role updates SHALL preserve unmanaged Keycloak role mappings, ensure USER is present, and ensure REVIEWER is present when ADMIN is assigned. The target Keycloak account identifier SHALL be named `accountId`, supplied in the request body, and SHALL NOT appear in the URL path or as a DTO field named `id`.

#### Scenario: Administrator updates account details
- **WHEN** an ADMIN submits valid editable fields and a target account identifier
- **THEN** the system updates those fields in Keycloak and returns the refreshed account without its password

#### Scenario: Administrator disables or re-enables an account
- **WHEN** an ADMIN updates enabled to false or true
- **THEN** the account becomes disabled or enabled in Keycloak without deleting the user

#### Scenario: Administrator cannot disable their own account
- **WHEN** an ADMIN submits their own account identifier and sets enabled to false
- **THEN** the system rejects the update with a conflict response and makes no account changes

#### Scenario: Account update path does not expose the identity-provider identifier
- **WHEN** an ADMIN updates an account
- **THEN** the target account identifier is sent in the request body and is absent from the URL path

#### Scenario: Non-administrator updates an account
- **WHEN** an authenticated user without ADMIN attempts to update an account
- **THEN** the system rejects the request as forbidden

#### Scenario: Account does not exist
- **WHEN** an ADMIN updates an unknown account id
- **THEN** the system returns not found and makes no change

### Requirement: `SP-UA-0004` Users can manage their own profile
The system SHALL allow an authenticated user to retrieve and update their own email, first name, last name, and password using the identity from their authenticated token. Self-service updates SHALL NOT change the username, managed roles, or enabled state. Passwords SHALL never be returned. Profile endpoints SHALL require an authenticated user through explicit method-level access metadata, and application services SHALL reject attempts to access another account identifier.

#### Scenario: User retrieves own profile
- **WHEN** an authenticated user requests their profile
- **THEN** the system returns their account identity and profile fields without credentials

#### Scenario: User updates own profile
- **WHEN** an authenticated user submits valid email, first name, last name, and an optional password for their profile
- **THEN** the system updates only those profile fields on the account identified by the token subject

#### Scenario: User cannot update another account or access fields
- **WHEN** a user submits a self-service profile update
- **THEN** the request cannot identify another account or change username, roles, or enabled state

#### Scenario: Profile application services reject another user's identifier
- **WHEN** an authenticated user invokes a profile read or update for a different account identifier
- **THEN** the application service rejects the request before contacting Keycloak

#### Scenario: Unauthenticated user accesses own profile
- **WHEN** a request to retrieve or update a profile has no authenticated identity
- **THEN** the system rejects the request as unauthorized

#### Scenario: Profile identity does not resolve
- **WHEN** an authenticated token subject does not identify a managed Keycloak account
- **THEN** the system returns not found without changing any account

