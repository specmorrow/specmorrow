---
sidebar_label: Project
---

## ADDED Requirements

### Requirement: `SP-P-0021` An administrator can remove a project and its linked data
The system SHALL let a caller with the `ADMIN` role remove any project, whether or not they are a member. Removal SHALL be a soft delete (sp-020) and SHALL, in the same transaction, remove the project's linked data: its memberships, its GitHub repository connection, its requirement decisions, its change-request and discussion threads with their messages, its review mentions and its change requesters. After removal the project, its saved specifications and changes, and its reviews SHALL NOT be returned by any read, including project lists, project-scoped reads, My reviews, mentions and analytics, and the project's reference SHALL return not found. The service SHALL NOT sync pull requests or submit pull-request approvals for a removed project. A caller without the `ADMIN` role SHALL NOT remove a project, and a caller without project access SHALL NOT discover the project through this operation. Removing a project that is already removed SHALL return not found.

#### Scenario: Administrator removes a project
- **WHEN** an administrator removes a project that has members, a GitHub connection, saved snapshots, decisions and threads
- **THEN** the service responds with no content
- **AND** the project no longer appears in any caller's project list and reading it returns not found

#### Scenario: Specs and reviews of a removed project are gone
- **WHEN** a former member reads the removed project's specifications, changes, decisions, threads or requirement versions
- **THEN** each read returns not found

#### Scenario: Cross-project views exclude a removed project
- **WHEN** a former member opens My reviews, their mentions or analytics after the project is removed
- **THEN** no decision, thread, mention or figure from the removed project is included

#### Scenario: Pull-request sync stops
- **WHEN** the scheduled pull-request sweep runs after a project is removed
- **THEN** it does not contact GitHub for the removed project's repository

#### Scenario: Removed data is retained
- **WHEN** a project is removed
- **THEN** the project and its linked records keep their rows with a deletion time set, and no row is physically deleted

#### Scenario: Owner without administrator role removes a project
- **WHEN** the owner without the `ADMIN` role attempts to remove the project
- **THEN** the request is denied and nothing is removed

#### Scenario: Caller lacks project access
- **WHEN** a caller without the `ADMIN` role who is neither owner nor active member attempts to remove a project
- **THEN** the service returns not found without disclosing project details

#### Scenario: Project is already removed
- **WHEN** an administrator removes a project that was already removed, without an idempotency key
- **THEN** the service returns not found

### Requirement: `SP-P-0022` Administrators remove a project from Settings after confirming
The Settings project edit form SHALL offer a Remove project action to callers with the `ADMIN` role. Choosing it SHALL open a confirmation dialog that names the project and states that its specifications, changes, decisions, threads and members are removed and that this cannot be undone from the workspace. The dialog SHALL offer Cancel and a destructive Remove project button. Only confirming SHALL call the removal API; Cancel, Escape, the close button and the backdrop SHALL close the dialog without removing anything. While the request runs, the confirm button SHALL be disabled. On success the workspace SHALL return to the project list without the removed project. On failure the dialog SHALL stay open and show an accessible error with a retry path. Callers without the `ADMIN` role SHALL NOT be offered the action. The service SHALL remain authoritative for authorization.

#### Scenario: Administrator opens the confirmation
- **WHEN** an administrator selects Remove project in Edit project
- **THEN** a dialog asks "Remove <project name>?" and lists what will be removed
- **AND** no removal request is sent

#### Scenario: Administrator confirms removal
- **WHEN** the administrator selects Remove project in the dialog
- **THEN** the workspace calls the removal API, closes the dialog and shows the project list without that project

#### Scenario: Administrator cancels
- **WHEN** the administrator selects Cancel, presses Escape, or clicks the backdrop
- **THEN** the dialog closes and the project remains unchanged

#### Scenario: Removal fails
- **WHEN** the removal request fails
- **THEN** the dialog stays open with an accessible error and the confirm button can be used again

#### Scenario: Non-administrator views a project
- **WHEN** a member or owner without the `ADMIN` role views Settings → Projects
- **THEN** no Remove project action is shown

## MODIFIED Requirements

### Requirement: `SP-P-0004` Project mutations honor idempotency keys

Project creation and removal and membership addition and removal SHALL accept an optional `Idempotency-Key` header. When a key is supplied, the service SHALL persist the claim and operation outcome atomically and SHALL replay the original response without repeating the state change for the same operation and request content. Reusing the key for different content within the caller's authorized project scope SHALL return `409 Conflict`. The service SHALL authorize the request target and verify the replay outcome belongs to that target before reporting a content mismatch; an outcome from another scope SHALL return `404 Not Found`. A request without a key SHALL execute normally without a replay guarantee.

#### Scenario: Project creation is replayed
- **WHEN** an administrator retries project creation with the same key and request content
- **THEN** the service returns the original project response and creates no second project

#### Scenario: Project removal is replayed
- **WHEN** an administrator retries removing a project with the same key after the removal succeeded
- **THEN** the service returns the original successful response without repeating the removal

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
