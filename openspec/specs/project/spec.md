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

### Requirement: `SP-P-0005` A user can manage projects from Settings

The authenticated workspace SHALL provide a Projects view under Settings that lists only projects returned as accessible to the signed-in caller. The view SHALL present loading, empty, and recoverable error states. It SHALL allow a caller with the `ADMIN` role to create a project with a non-blank name; callers without that role SHALL not be offered project creation. The service SHALL remain authoritative for authorization.

#### Scenario: View accessible projects
- **WHEN** an authenticated user opens Settings → Projects and project loading succeeds
- **THEN** the UI displays the projects returned by the caller-scoped project listing endpoint

#### Scenario: No accessible projects
- **WHEN** an authenticated user opens Settings → Projects and the list is empty
- **THEN** the UI displays an empty state

#### Scenario: Load projects fails
- **WHEN** the project listing request fails
- **THEN** the UI explains that projects could not be loaded and offers a retry action

#### Scenario: Administrator creates a project
- **WHEN** a user with the `ADMIN` role submits a non-blank project name
- **THEN** the UI submits the name to the project API and displays the returned project on success

#### Scenario: Non-administrator views projects
- **WHEN** a user without the `ADMIN` role opens Settings → Projects
- **THEN** the UI lists their accessible projects without offering project creation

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

### Requirement: `SP-P-0007` Users manage projects through focused forms
The authenticated workspace SHALL provide focused create and edit forms under Settings. The create form SHALL only be offered to a caller with the `ADMIN` role. The edit form SHALL allow a caller with the `ADMIN` role to change the project name. Project responses SHALL identify whether the authenticated caller can manage the project and whether they are an active member, and the workspace SHALL only offer edit actions for manageable projects. Forms SHALL present validation and recoverable request errors accessibly. The workspace SHALL NOT display the generated internal project reference in the project list or edit form.

#### Scenario: Administrator opens create form
- **WHEN** a user with the `ADMIN` role selects New project
- **THEN** the workspace displays a focused project name form

#### Scenario: Administrator creates a project
- **WHEN** an administrator submits a non-blank name
- **THEN** the workspace creates the project through the API and returns to the project list with the created project visible

#### Scenario: User opens project edit form
- **WHEN** an administrator selects Edit for a project
- **THEN** the workspace displays the current name in an edit form without displaying the generated internal project reference

#### Scenario: Project manager saves a new name
- **WHEN** an administrator submits a non-blank changed name
- **THEN** the workspace persists the name through the API and shows the updated project in the list

#### Scenario: Form request fails
- **WHEN** a create or rename request fails
- **THEN** the workspace retains the entered value and presents an accessible error with a retry path

#### Scenario: Non-administrator opens project list
- **WHEN** a user without the `ADMIN` role opens Settings → Projects
- **THEN** the user can see accessible projects but is not offered project creation

#### Scenario: Member without management permission views a project
- **WHEN** a project member or owner without the `ADMIN` role views Settings → Projects
- **THEN** the project is listed without an edit action or displayed internal reference

### Requirement: `SP-P-0018` Members can read a saved specification as rendered content

The project workspace SHALL render saved specification Markdown as structured content while preserving a source view. In a current baseline spec, each requirement SHALL be one row that opens its requirement page (`SP-RV-0037`). In other specs, requirements SHALL be independently collapsible. Scenarios SHALL remain under their requirement. Rendered content SHALL remain inert. The detail view SHALL show counts and provenance from the selected snapshot, and related active and archived changes only when their saved files identify the selected capability. It SHALL NOT imply that the snapshot contains decision history that is unavailable.

#### Scenario: Read a baseline specification

- **WHEN** a project member opens a baseline spec from the specs list
- **THEN** its Markdown is rendered with purpose and one row per requirement, and the member can switch to the exact saved source

#### Scenario: Toggle a requirement

- **WHEN** a member collapses a requirement of an archived or change spec
- **THEN** only that requirement's statement and scenarios are hidden until it is expanded again

#### Scenario: Open a baseline requirement

- **WHEN** a member selects a requirement row of a current baseline spec
- **THEN** that requirement's page opens with its text and scenarios instead of expanding the row

#### Scenario: Open related changes and versions

- **WHEN** the selected capability has active or archived delta specs in the saved snapshot
- **THEN** the detail view lists those changes and lets the member open their saved files

#### Scenario: Bookmark a saved specification

- **WHEN** a member copies or reloads the project URL while a spec is open
- **THEN** the same saved spec is restored from the authorized project snapshot, and browser history returns to the prior view

#### Scenario: Read a delta spec

- **WHEN** a member selects an active or archived change's spec file
- **THEN** the file uses the same rendered/source view while retaining its snapshot provenance

#### Scenario: No audit events are available

- **WHEN** the snapshot contains no audit-event source for the selected specification
- **THEN** the detail view says decision history is unavailable from this snapshot and shows no invented decision events

#### Scenario: Rendered content contains HTML or unsafe links

- **WHEN** saved Markdown includes raw HTML or a dangerous URL
- **THEN** it is displayed inertly and cannot execute script or navigate to an unsafe URL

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

### Requirement: `SP-P-0012` Members can open a project overview

The authenticated workspace SHALL list accessible projects on its root Overview and provide an Open project action for each project there and under Settings → Projects, independently of management permission. The project overview SHALL show the project name and provide a return to the workspace Overview. Project access SHALL use existing member-scoped APIs. Missing and inaccessible projects SHALL produce the same non-disclosing unavailable state without displaying cached project content. Generated internal references SHALL NOT be displayed as page content.

#### Scenario: Member opens a project
- **WHEN** an owner or assigned member selects Open project from either project list
- **THEN** the matching project's overview opens and displays its name

#### Scenario: User has no projects
- **WHEN** the workspace Overview receives an empty accessible-project list
- **THEN** it displays an empty state and offers project creation only to administrators

#### Scenario: Project list request fails
- **WHEN** loading accessible projects on the workspace Overview fails
- **THEN** a recoverable error and retry action appear instead of an empty list

#### Scenario: Project cannot be read
- **WHEN** the project is missing or the caller lacks access, including access lost after the page was opened
- **THEN** the same unavailable state appears and previously displayed project content is cleared

### Requirement: `SP-P-0013` Overview figures describe one saved snapshot

The overview SHALL display baseline capability count, baseline requirement count with scenario count, archived change count, and active-change entry count using the source rules below. Baseline and archive figures SHALL use the same default-branch snapshot, identified by source commit and retrieval time. Active-change entries SHALL combine the last successful PR collection with main-only active changes; suppress a main-only entry when an open PR imports that directory, and keep separate entries for different PRs touching that directory. Each PR/directory pair SHALL count once. The overview SHALL omit the descriptive subtitle, repository connection diagnostics, saved snapshot identifiers and synchronization timestamps. Source provenance SHALL remain available when opening saved content. A baseline capability SHALL be a distinct `specs/**/spec.md` path. Requirements and scenarios SHALL count ATX headings named `Requirement:` and `Scenario:` respectively, ignoring fenced code blocks. Baseline change counts SHALL count distinct change directories with recognized files, not files, with active `changes/<name>/` separated from archived `changes/archive/<name>/` or `archive/<name>/`. Delta specs SHALL NOT contribute to baseline counts. Without a saved baseline snapshot, baseline/archive figures SHALL be unavailable rather than invented zeroes; successfully saved PR entries SHALL remain browsable independently.

#### Scenario: Snapshot contains several content types
- **WHEN** a snapshot includes two baseline specs, one active change with multiple files, and one archived change with multiple files and the successfully synchronized PR collection is empty
- **THEN** the overview reports two capabilities, one active change, one archived change, and requirement and scenario totals from the baseline specs only

#### Scenario: Example headings appear in code
- **WHEN** a baseline spec contains requirement or scenario headings inside a fenced code example
- **THEN** those example headings do not increase the totals

#### Scenario: A content category is absent
- **WHEN** the successfully loaded baseline snapshot or PR collection has no entries for its content category
- **THEN** that category displays a count of zero and an appropriate empty list

#### Scenario: PR candidates and main changes overlap
- **WHEN** two open PRs import the same directory already present on main and another main-only change exists
- **THEN** the list and active count contain three entries, the duplicate main card is suppressed, and baseline/archive totals remain unchanged

### Requirement: `SP-P-0014` Members can browse baseline specs and saved changes

The overview SHALL present a baseline table with capability path, requirement count, and scenario count, plus separate active and archived change lists. Baseline filtering SHALL match capability path or saved file content case-insensitively and SHALL NOT alter project totals. Lists SHALL use stable path/name ordering and expose every item, including on narrow screens. Selecting a capability SHALL open its saved spec; selecting a change SHALL expose its saved files. The read-only file view SHALL show normalized path, source commit, and exact saved content as escaped text, without executing repository HTML or scripts. Returning SHALL preserve the selected project and baseline filter. Archived entries SHALL NOT imply a completion date or approval status absent from the snapshot.

#### Scenario: Filter baseline specs
- **WHEN** a member enters a query matching a capability path or its saved content
- **THEN** only matching baseline rows appear and project totals remain unchanged

#### Scenario: No capabilities match
- **WHEN** a filter matches no baseline spec
- **THEN** a no-matches state allows the member to clear the filter

#### Scenario: Inspect an active or archived change
- **WHEN** a member selects an entry in either change list
- **THEN** its files are available by normalized path and opening a file displays exact saved content from the overview's snapshot

#### Scenario: Read a baseline spec safely
- **WHEN** a member opens a baseline spec containing HTML or script text and then returns
- **THEN** its source is shown as inert text and the previous project and filter are restored

### Requirement: `SP-P-0015` Overview actions preserve snapshot and permission boundaries

Connection state SHALL control available overview actions independently from saved snapshot availability; connection diagnostics SHALL not be displayed in the overview. It SHALL offer Refresh to any authorized project member with a connected repository and Project settings only when the project API reports management permission. Refresh SHALL be explicit, prevent duplicate concurrent submissions, and update baseline-derived content together on baseline success and PR-derived content together on PR discovery success. Refresh SHALL request both baseline synchronization and immediate PR discovery; each source SHALL retain its own safe failure and last-success state, so one source succeeding cannot hide another source failing. A refresh or PR discovery failure SHALL show one compact accessible warning with a Retry action, without displaying technical error details or separate discovery status text. Opening the overview SHALL NOT trigger remote synchronization. A failed refresh SHALL display a safe recoverable error and retain the last successful snapshot. A disconnected project's saved snapshot SHALL remain browsable with its provenance, without a refresh action. Initial data requests SHALL expose accessible loading and retry states; a failed snapshot read SHALL NOT be represented as no saved snapshot. Changing projects SHALL clear previous content and ignore late responses for the previous project.

#### Scenario: Member refreshes a connected project
- **WHEN** a member without management permission opens a connected project's overview and selects Refresh
- **THEN** Refresh is offered without Project settings, duplicate submissions are prevented, and each successfully synchronized source replaces its own figures and lists together

#### Scenario: Manager opens settings
- **WHEN** a caller whose project response grants management permission selects Project settings
- **THEN** the existing edit form opens for that project

#### Scenario: Refresh fails
- **WHEN** synchronization fails while a saved snapshot is displayed
- **THEN** a compact retryable warning appears and the previous snapshot, figures, and files remain available

#### Scenario: No snapshot exists
- **WHEN** loading succeeds but the project has no saved snapshot
- **THEN** the page explains that no snapshot is available, offers Refresh if connected, and otherwise offers connection settings only to managers

#### Scenario: Repository is disconnected
- **WHEN** the project has a saved snapshot but no active connection
- **THEN** saved content and its commit and retrieval time remain visible alongside the disconnected state without a Refresh action

#### Scenario: Snapshot read fails
- **WHEN** reading snapshot data fails
- **THEN** an accessible error and retry action appear without asserting that the snapshot is absent

#### Scenario: Project changes during loading
- **WHEN** the user opens another project before the previous project's requests finish
- **THEN** the previous project's content is cleared and late responses cannot populate the new project's overview

#### Scenario: Refresh discovers a new PR while main is unchanged
- **WHEN** a member presses Refresh after an OpenSpec PR is opened without changing main
- **THEN** the saved PR appears without changing baseline or archive content

#### Scenario: Only one refresh source succeeds
- **WHEN** baseline sync succeeds but PR discovery fails, or PR discovery succeeds but baseline sync fails
- **THEN** the successful source updates and the failed source retains saved content with one compact accessible warning and retry action

### Requirement: `SP-P-0016` Baseline specs are grouped by domain

The baseline SHALL default to expanded domain groups derived from the first capability path segment, with ungrouped capabilities collected under General. Each group SHALL show its code, readable name, capability count, and aggregate requirement and scenario counts. A domain SHALL use the readable name its specs declare in their front matter; a domain whose specs declare none SHALL use a readable path-derived name. Capability rows SHALL show a readable name and the original path, preserving file access. The user SHALL be able to collapse individual groups, collapse or expand all groups, and switch between Grouped and All specs views. Search SHALL match names, domain labels, paths, and content, reveal matching rows even inside collapsed groups, and hide groups with no matches. Group totals and project totals SHALL continue to describe the complete saved baseline. Global totals SHALL appear only above the list; the sidebar SHALL NOT duplicate them in a Baseline at a glance panel. These controls SHALL use keyboard-operable buttons with announced selection and expansion state.

#### Scenario: Browse grouped baseline
- **WHEN** a snapshot contains specs under adm and bil that declare the domain names System Admin and Billing, plus a top-level capability
- **THEN** expanded System Admin, Billing, and General groups show readable spec names, paths, and exact aggregate totals

#### Scenario: Collapse and expand domains
- **WHEN** a user collapses a domain or uses Collapse all or Expand all
- **THEN** the corresponding spec rows are hidden or restored and the group buttons announce expansion state

#### Scenario: Search within collapsed groups
- **WHEN** a user searches for a matching name, domain label, path, or content while its domain is collapsed
- **THEN** matching rows are visible, unrelated groups are omitted, and full-baseline totals remain unchanged

#### Scenario: Switch to the flat view
- **WHEN** a user selects All specs and subsequently Grouped
- **THEN** the baseline switches between a flat list and domain groups without losing the query or changing saved content

### Requirement: `SP-P-0017` Overview previews are limited to ten changes
Active entries SHALL show PR number/title, draft state, GitHub link and saved head SHA when PR-backed, or default-branch provenance when main-only. PR entries SHALL sort by GitHub update time descending, then number and directory; main-only entries SHALL follow in path order. Opening a PR entry SHALL use its own saved head content and source-scoped decisions, without changing the baseline selection. The overview SHALL show at most ten open changes and ten archived changes. Archived changes SHALL appear newest first using an ISO date prefix in the archive directory name; undated entries SHALL follow dated entries in stable name order. The UI SHALL NOT claim an archive event timestamp absent from the snapshot. All changes and View archive links SHALL open complete project-scoped lists instead of expanding the overview. Global counts SHALL describe the complete source-aware active list and baseline archive list regardless of preview limits.

#### Scenario: Preview many changes
- **WHEN** the combined source-aware list contains more than ten open changes and the saved baseline contains more than ten archived changes
- **THEN** the overview shows ten of each, with the latest dated archives first, and links expose their complete lists without changing source-aware totals

#### Scenario: Browse a PR-backed change
- **WHEN** a member opens an imported draft or ready PR entry
- **THEN** its saved files, head SHA, PR metadata and GitHub link are shown using the shared panels and rendered/source views

#### Scenario: Overview omits operational diagnostics
- **WHEN** saved baseline and PR content is displayed
- **THEN** the overview omits the subtitle, repository diagnostics, snapshot identifiers, and PR discovery timestamps, while saved content remains browsable

### Requirement: `SP-P-0019` Recording decisions requires project membership

The system SHALL accept a requirement decision only from the project's owner or an active member. A caller with the `ADMIN` role who is not a member SHALL be able to read a project's decisions and decision history but SHALL NOT record a decision. As the only exception, a caller with the `ADMIN` role SHALL be able to commit a decision import under `SP-RV-0020`. Every imported decision SHALL be attributed to a mapped account that is the owner or an active member when the import is committed, never to the importing administrator. The project response SHALL report whether the caller is an active member, and the workspace SHALL only offer decision controls to members.

#### Scenario: Member records a decision

- **WHEN** an active project member records a decision on a requirement
- **THEN** the decision is stored and attributed to that member

#### Scenario: Unassigned administrator records a decision

- **WHEN** a user with the `ADMIN` role who is not a member records a decision
- **THEN** the request is denied and no decision is stored

#### Scenario: Unassigned administrator views decisions

- **WHEN** a user with the `ADMIN` role who is not a member opens a change
- **THEN** the workspace shows its decisions and activity without decision controls

#### Scenario: Administrator imports decisions for members

- **WHEN** a user with the `ADMIN` role commits an import whose reviewers map to active members
- **THEN** the decisions are stored and attributed to those members, not to the administrator

### Requirement: `SP-P-0020` Administrators manage members from project settings

The Settings project edit form SHALL show a Members panel to callers with the `ADMIN` role. The create form SHALL explain that members are added after the project exists. The panel SHALL list active members with avatar and name, marking the owner, and SHALL present loading, empty and recoverable error states. It SHALL let the administrator add a workspace account that is not yet a member by choosing it from a searchable list of accounts, and remove any member except the owner. The project overview SHALL NOT show membership controls. Callers without the `ADMIN` role SHALL NOT be shown the panel. The service SHALL remain authoritative for authorization.

#### Scenario: Administrator views members

- **WHEN** an administrator opens Edit project under Settings → Projects
- **THEN** the Members panel lists each active member once with avatar and name, and marks the owner

#### Scenario: Administrator adds a member

- **WHEN** an administrator chooses an account that is not a member and confirms Add
- **THEN** the workspace adds it through the membership API and the account appears in the member list

#### Scenario: Administrator removes a member

- **WHEN** an administrator removes a non-owner member
- **THEN** the workspace removes it through the membership API and the member disappears from the list

#### Scenario: Owner cannot be removed

- **WHEN** an administrator views the owner in the Members panel
- **THEN** no remove action is offered for the owner

#### Scenario: Membership request fails

- **WHEN** loading, adding or removing members fails
- **THEN** the panel keeps the current list and shows an accessible error with a retry path

#### Scenario: Non-administrator opens a project

- **WHEN** a member without the `ADMIN` role opens Settings → Projects or the project overview
- **THEN** no Members panel or membership controls are shown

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

