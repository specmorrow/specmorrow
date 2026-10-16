---
sidebar_label: Project
---

# Project Specification

## Purpose

Defines project identity, member-scoped access, and project membership management.

## Requirements

### Requirement: `SP-P-0001` An administrator can create a project

The system SHALL let an authenticated administrator with the `ADMIN` role create a project with a required name. The project SHALL receive a stable, server-generated `internalRef`, and its creator SHALL become its owner and initial member.

#### Scenario: Create a project

- **WHEN** an authenticated administrator creates a project with a non-blank name
- **THEN** the project is created with a stable `internalRef` and that user as owner and member

#### Scenario: A project name is missing

- **WHEN** an authenticated administrator submits a blank project name
- **THEN** the project is not created and the user is told that a name is required

#### Scenario: A non-administrator attempts to create a project

- **WHEN** an authenticated caller without the `ADMIN` role attempts to create a project
- **THEN** the request is denied and no project is created

#### Scenario: An unauthenticated caller creates a project

- **WHEN** a caller without a valid identity attempts to create a project
- **THEN** the request is denied and no project is created

### Requirement: `SP-P-0002` Project information is limited to its members

The system SHALL let a project's owner, its assigned members, and any caller with the `ADMIN` role find and read that project and its project-scoped data. A caller without the `ADMIN` role who is outside the project SHALL NOT receive its details or discover it through their project list. No platform role other than `ADMIN` SHALL grant access to unrelated project content.

#### Scenario: List accessible projects

- **WHEN** an authenticated user without the `ADMIN` role lists projects
- **THEN** the result contains only projects they own or have joined

#### Scenario: Administrator lists projects

- **WHEN** an authenticated user with the `ADMIN` role lists projects
- **THEN** the result contains every project, including projects they neither own nor joined

#### Scenario: Read an assigned project

- **WHEN** an owner or assigned member opens their project
- **THEN** the project details are available to them

#### Scenario: Administrator reads an unassigned project

- **WHEN** a user with the `ADMIN` role who is neither owner nor member requests a project or its project-scoped data
- **THEN** the project details and data are returned

#### Scenario: Read another project's information

- **WHEN** a user without the `ADMIN` role who is neither owner nor member requests a project or its project-scoped data
- **THEN** the request is denied without revealing the project's content

### Requirement: `SP-P-0003` A project manager can maintain membership

The system SHALL let a caller with the `ADMIN` role add and remove members of any project. The owner SHALL remain a member. A caller without the `ADMIN` role, including the owner, SHALL NOT change membership. Removing a member SHALL retain the membership record as deleted, exclude it from normal reads, and preserve its revision history. A removed member MAY be added again.

#### Scenario: Add a member

- **WHEN** an administrator adds a user to the project
- **THEN** that user can access the project and appears once in its member list

#### Scenario: Remove a member

- **WHEN** an administrator removes a non-owner member
- **THEN** that user loses access, the membership is retained as deleted, and the active member list excludes it

#### Scenario: Re-add a removed member

- **WHEN** an administrator adds a user whose earlier membership was removed
- **THEN** the user has one active membership and prior membership history remains available

#### Scenario: An assigned administrator manages members

- **WHEN** a project member with the `ADMIN` role changes membership
- **THEN** the change takes effect

#### Scenario: An unassigned administrator manages members

- **WHEN** a user with the `ADMIN` role who is not a member of the project changes its membership
- **THEN** the change takes effect

#### Scenario: A member attempts to manage membership

- **WHEN** a member or owner without the `ADMIN` role changes membership
- **THEN** the request is denied and membership remains unchanged

#### Scenario: Remove the owner

- **WHEN** an administrator attempts to remove the owner from membership
- **THEN** the request is rejected and the owner retains access

### Requirement: `SP-P-0004` Project mutations honor idempotency keys

Project creation and membership addition and removal SHALL accept an optional `Idempotency-Key` header. When a key is supplied, the service SHALL persist the claim and operation outcome atomically and SHALL replay the original response without repeating the state change for the same operation and request content. Reusing the key for different content within the caller's authorized project scope SHALL return `409 Conflict`. The service SHALL authorize the request target and verify the replay outcome belongs to that target before reporting a content mismatch; an outcome from another scope SHALL return `404 Not Found`. A request without a key SHALL execute normally without a replay guarantee.

#### Scenario: Project creation is replayed
- **WHEN** an administrator retries project creation with the same key and request content
- **THEN** the service returns the original project response and creates no second project

#### Scenario: Membership addition is replayed
- **WHEN** a project manager retries adding the same subject with the same key and request content
- **THEN** the service returns the original member response and creates no second membership

#### Scenario: Membership removal is replayed
- **WHEN** a project manager retries removing a member with the same key and request content
- **THEN** the service returns the original successful response and does not repeat the removal

#### Scenario: A key is reused with different content in the same scope
- **WHEN** a caller reuses a key for the same operation within the same authorized project but changes the request content
- **THEN** the service returns `409 Conflict` and performs no state change

#### Scenario: A key resolves to another project
- **WHEN** a caller uses a key whose outcome belongs to a different project than the authorized request target
- **THEN** the service returns `404 Not Found` without disclosing the other project's outcome

#### Scenario: A project mutation has no key
- **WHEN** a caller performs a project mutation without an `Idempotency-Key`
- **THEN** the service executes the mutation normally without recording a replay claim

### Requirement: `SP-P-0006` A project manager can rename a project
The system SHALL allow a caller with the `ADMIN` role to change any project's non-blank name. The project reference and owner SHALL remain unchanged. A caller without the `ADMIN` role SHALL NOT rename a project, and a caller without project access SHALL NOT discover the project through this operation.

#### Scenario: Administrator renames a project
- **WHEN** a user with the `ADMIN` role submits a non-blank project name, whether or not they are a member
- **THEN** the project name is updated and its reference and owner remain unchanged

#### Scenario: Owner without administrator role renames a project
- **WHEN** the owner without the `ADMIN` role submits a rename
- **THEN** the request is denied and the project name remains unchanged

#### Scenario: Member without management permission renames a project
- **WHEN** a project member without the `ADMIN` role submits a rename
- **THEN** the request is denied and the project name remains unchanged

#### Scenario: Caller lacks project access
- **WHEN** a caller without the `ADMIN` role who is neither owner nor active member submits a rename
- **THEN** the service returns not found without disclosing project details

#### Scenario: Project name is blank
- **WHEN** an administrator submits a blank project name
- **THEN** the request is rejected and the project remains unchanged

### Requirement: `SP-P-0008` A project can connect one GitHub repository

The system SHALL let a project owner or assigned administrator select a deployment-configured GitHub App and connect one repository accessible to that App. The service SHALL resolve the installation for the selected App and repository; the user SHALL NOT supply App or installation IDs. The connection SHALL persist the App ID, resolved installation ID, GitHub repository ID, owner/name, and status, and SHALL start retrieval of its OpenSpec content. Project repository mutations SHALL accept the optional `Idempotency-Key` header.

#### Scenario: Connect an accessible repository
- **WHEN** a project owner or assigned administrator selects a configured App and connects a repository available to one of its installations
- **THEN** the project shows that repository as connected and begins retrieving its OpenSpec content

#### Scenario: Choose a configured GitHub App
- **WHEN** an authorized project member opens the GitHub connection settings
- **THEN** the system lists configured GitHub Apps without exposing private keys, and the member does not enter an App ID or installation ID

#### Scenario: Repository is inaccessible
- **WHEN** a project owner or assigned administrator selects a repository the installation cannot read
- **THEN** the connection is rejected and the project's existing connection is unchanged

#### Scenario: A project member attempts to change the connection
- **WHEN** a project member without project-management permission tries to connect or replace a repository
- **THEN** the request is rejected and the project's connection is unchanged

### Requirement: `SP-P-0009` Project members can see connection state without credentials

The system SHALL show authorized project members which GitHub repository is connected and whether the connection can be used, without exposing installation credentials.

#### Scenario: View a connected repository
- **WHEN** an authorized project member opens project connection settings
- **THEN** the repository identity and connection status are shown without a token, private key, or installation credential

#### Scenario: View a project without a connection
- **WHEN** an authorized project member opens settings for a project with no connected repository
- **THEN** the project is shown as not connected

### Requirement: `SP-P-0010` A project owner or assigned administrator can disconnect a repository

The system SHALL let a project owner or assigned administrator disconnect the repository. Disconnecting SHALL stop future retrieval from that connection while keeping previously saved OpenSpec snapshots available to authorized users.

#### Scenario: Disconnect a repository
- **WHEN** a project owner or assigned administrator disconnects the repository
- **THEN** the project has no active GitHub connection and previously saved snapshots remain readable

#### Scenario: Unauthorized disconnect
- **WHEN** a project member without project-management permission tries to disconnect the repository
- **THEN** the request is rejected and the connection remains active

### Requirement: `SP-P-0011` Projects can use different GitHub App installations

The system SHALL allow different projects to bind repositories through different configured GitHub Apps and installations. Private keys and access tokens SHALL remain outside the application database and SHALL NOT appear in API responses or logs.

#### Scenario: Two projects use different installations
- **WHEN** authorized project managers connect repositories through different configured App installations
- **THEN** each project syncs only through its stored App and installation binding

#### Scenario: Selected App credentials are unavailable
- **WHEN** a project manager selects an App whose deployment-managed private key is missing or invalid
- **THEN** the connection or synchronization fails with a safe actionable error and no credential value is disclosed
