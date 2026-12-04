---
sidebar_label: OpenSpec
---

# openspec Specification

## Purpose
Importing a connected GitHub repository's OpenSpec content as immutable snapshots, and discovering the OpenSpec changes in its open pull requests.

## Requirements

### Requirement: `SP-O-0001` A connected project imports its OpenSpec content

The system SHALL retrieve recognized OpenSpec content from the connected GitHub repository's default branch and save a project-scoped snapshot. Recognized content SHALL include current specifications (`openspec/specs/**/spec.md` or `specs/**/spec.md`), active changes, and archived changes (`openspec/changes/archive/`, `openspec/archive/`, `changes/archive/`, or `archive/`). A successful snapshot SHALL identify the repository and exact source commit from which every file was read, persist each file's content and content hash, preserve paths relative to the OpenSpec root, and distinguish archived from active changes.

#### Scenario: Repository has specs, active changes, and archived changes
- **WHEN** retrieval finds valid current specs, active changes, and archived changes in the connected repository
- **THEN** the project has a saved snapshot containing those files, their normalized paths, archive state, and source commit

#### Scenario: Repository contains only some OpenSpec content types
- **WHEN** retrieval finds valid OpenSpec content but the repository has no specs, no active changes, or no archived changes
- **THEN** the snapshot contains the recognized files and the absent content types are shown as empty

#### Scenario: Repository has no recognizable OpenSpec content
- **WHEN** retrieval finds no recognizable current specs, active changes, or archived changes
- **THEN** the project is told that no usable OpenSpec content was found and no new snapshot is saved

#### Scenario: Repository changes during retrieval
- **WHEN** the repository's default branch advances while content is being retrieved
- **THEN** every file in the saved snapshot still comes from one identified source commit

### Requirement: `SP-O-0002` Project members can refresh and inspect OpenSpec snapshots

The system SHALL let an authorized project member refresh OpenSpec content from the connected repository and see the latest successful snapshot's source commit and retrieval time. A repeated retrieval of the same source commit SHALL NOT create a duplicate snapshot.

#### Scenario: Refresh after a repository update
- **WHEN** an authorized project member refreshes after the repository's OpenSpec content changes
- **THEN** a new snapshot becomes current and the previous snapshot remains available

#### Scenario: Read a prior specification version
- **WHEN** an authorized project member inspects a prior successful snapshot
- **THEN** the member can read the exact file contents and paths saved from that snapshot's source commit

#### Scenario: Refresh the same repository version
- **WHEN** an authorized project member refreshes without a new source commit
- **THEN** the existing snapshot remains current without a duplicate

### Requirement: `SP-O-0003` Retrieval failures preserve the last successful snapshot

The system SHALL report an OpenSpec retrieval or validation failure and SHALL leave the last successful snapshot available. It SHALL NOT present a failed or partial retrieval as the current snapshot.

#### Scenario: GitHub cannot provide the files
- **WHEN** GitHub is unavailable or the installation loses access during retrieval
- **THEN** the project shows a retrieval failure and the last successful snapshot remains unchanged

#### Scenario: OpenSpec content is invalid or incomplete
- **WHEN** retrieved files fail the project's import rules
- **THEN** no partial snapshot is saved and the project shows why the retrieval failed

### Requirement: `SP-O-0012` Discovery isolates a failing PR
When one PR cannot be imported (its file list exceeds GitHub's limit, its head moves or becomes unreadable during discovery, or its content fails validation), PR discovery SHALL record an error for that PR and SHALL still publish every other PR. The failed PR SHALL keep its last saved version, or, without one, SHALL be listed without files. Only a failure to enumerate the repository's open PRs, a rate limit, a transient GitHub failure or an exhausted time budget SHALL fail the whole discovery. A PR that is closed or merged SHALL have its final state recorded once, and SHALL NOT be requested from GitHub again on later synchronizations.

#### Scenario: One PR too large
- **WHEN** PR 80 changes more files than GitHub lists and PR 42 is a normal PR change
- **THEN** PR 42 is published, and PR 80 shows an error

#### Scenario: A moved head keeps the last version
- **WHEN** PR 42 was imported and its head ref no longer matches its metadata on the next synchronization
- **THEN** synchronization succeeds, and PR 42 keeps its saved version with an error

#### Scenario: Closed PR settled once
- **WHEN** PR 30 was closed and its final state recorded
- **THEN** later synchronizations make no GitHub request for PR 30

### Requirement: `SP-O-0014` GitHub tokens are scoped to one repository and one purpose
Each installation token SHALL be requested for the single repository it is used on and with only the permissions its purpose needs: `contents: read` to verify a repository and fetch Git content, `pull_requests: read` to discover PRs, and `pull_requests: write` to submit a review. When an installation has not granted a requested permission, the operation SHALL fail with a message that names the missing App permission.

#### Scenario: Discovery uses a read-only token
- **WHEN** PR discovery requests an installation token
- **THEN** the request names the connected repository and asks only for `pull_requests: read`

### Requirement: `SP-O-0015` Secondary rate limits defer synchronization
A GitHub response 429, or 403 with `Retry-After` or with `X-RateLimit-Remaining: 0`, SHALL be treated as a rate limit: the synchronization SHALL fail with a retry time and SHALL NOT contact GitHub for that repository before it.

#### Scenario: A secondary rate limit defers discovery
- **WHEN** GitHub answers the PR listing with 403 and `Retry-After: 3600`
- **THEN** the collection records a retry time, and a synchronization before it makes no GitHub request

### Requirement: `SP-O-0004` Connected repositories discover OpenSpec change pull requests

The system SHALL discover all open pull requests, including drafts and PRs targeting non-default branches, in the connected repository using its configured GitHub App installation with Contents: read and Pull requests: read. It SHALL exhaust pagination and select active change directories containing changed markdown files under `openspec/changes/<name>/` or `changes/<name>/`, excluding archive directories. Renames SHALL consider current and previous paths; wholly deleted directories SHALL NOT become active entries. Discovery SHALL NOT select unrelated unchanged directories inherited from the base branch. Metadata SHALL include PR number, title, URL, draft state, base/head refs, head repository identity, exact head SHA and GitHub update time.

#### Scenario: Discover multiple change PRs across pages
- **WHEN** open PRs span multiple result pages and include a draft, a non-default-target PR, an archive-only PR, and an unrelated PR
- **THEN** every PR touching an active change directory is discovered with its metadata and the unrelated and archive-only PRs are excluded

#### Scenario: Rename or delete change content
- **WHEN** a PR renames a recognized file or deletes files from a change directory
- **THEN** matching surviving change directories are selected using both names and wholly deleted directories are excluded

#### Scenario: Required PR permission is missing
- **WHEN** the installation cannot list pull requests because the permission is absent
- **THEN** synchronization reports a safe actionable permission error and does not publish an empty successful collection

### Requirement: `SP-O-0005` PR change imports preserve exact source and prior revisions

The system SHALL save complete recognized markdown content of each selected change directory at one resolved PR head SHA, with normalized paths and hashes, separately from default-branch snapshots. It SHALL reuse an existing project/repository/PR/head revision rather than duplicate it. All pages and files SHALL be validated before publishing a complete collection generation. A failed PR listing, remote failure, rate limit or deadline exhaustion SHALL leave the last complete collection available with a safe stale/error state; without one, the state SHALL be unavailable. A failure of a single PR (a changed head/state during retrieval, an inaccessible head, a truncated file list or an import-limit violation) SHALL follow `SP-O-0012`. Earlier revisions SHALL remain readable by authorized members. PR retrieval SHALL NOT alter baseline or archive snapshots.

#### Scenario: Import and repeat a PR head
- **WHEN** a selected directory contains both changed and unchanged markdown files and its head is synchronized twice
- **THEN** the complete directory is saved from that head once and inherited unrelated changes and baseline data are not imported into that candidate

#### Scenario: Head changes during retrieval
- **WHEN** a PR is force-pushed or closed before the fetched head/state is revalidated
- **THEN** that PR's attempt is discarded without mixing commits, and the PR keeps its last saved version with an error (`SP-O-0012`)

#### Scenario: A collection import is incomplete
- **WHEN** a page of the open-PR listing fails, GitHub rate-limits the request, or a work deadline expires
- **THEN** the previous complete collection remains available with a safe error and no partial successful generation is published

#### Scenario: A later head changes one requirement
- **WHEN** a PR advances successfully after a saved revision
- **THEN** its current content uses the new exact SHA and the previous revision remains readable without replacing the baseline snapshot

### Requirement: `SP-O-0006` PR lifecycle and binding changes are reconciled safely

After complete successful discovery, the system SHALL remove closed/merged PRs and removed change directories from active candidates while retaining their history and observed lifecycle. It SHALL NOT infer closure from a failed or incomplete listing. Disconnect SHALL stop future PR discovery and retain historical imports. A result fetched for a disconnected or replaced binding SHALL NOT become current for a new binding. Failure on one project SHALL NOT prevent other connected projects being attempted.

#### Scenario: A known PR closes or merges
- **WHEN** successful discovery confirms a previously imported PR is closed or merged
- **THEN** its candidates leave the active list, their lifecycle/history remains available, and no archived OpenSpec directory is invented

#### Scenario: Connection changes during retrieval
- **WHEN** a project disconnects or changes repository while an import is in flight
- **THEN** the old binding's result is not published for the current connection and previously saved history is retained

#### Scenario: One project's discovery fails
- **WHEN** discovery fails for one connected project during a scheduled sweep
- **THEN** its last complete data is retained and the sweep continues to other projects within its work budget

### Requirement: `SP-O-0007` Members can synchronize and read saved PR changes

The system SHALL offer authenticated project members a PR collection read and an immediate PR synchronization operation. Reads SHALL return persisted content, provenance and last-attempt/success/error state without making GitHub requests. Missing/inaccessible scopes SHALL produce the same non-disclosing 404; unauthenticated access SHALL be denied. Manual synchronization SHALL share a per-binding distributed lock with scheduled synchronization; contention SHALL return a documented in-progress 409 without changing saved content. Optional Idempotency-Key SHALL replay the original completed scoped outcome; changed content SHALL return 409 only after scope checks, other-scope reuse SHALL return 404, and failed remote fetches SHALL NOT consume the key. No credentials or database IDs SHALL be returned. External reviewers SHALL receive requirement text only, with scenario content redacted at every PR-content API boundary as required by sp-017.

#### Scenario: A member refreshes PR changes
- **WHEN** a member synchronizes a connected project's PRs and reads the resulting collection
- **THEN** the response contains saved PR metadata/content and truthful synchronization state without credentials or database IDs

#### Scenario: Unauthorized PR access
- **WHEN** an unauthenticated caller or nonmember reads or synchronizes PR data
- **THEN** access is denied and inaccessible and missing project scopes remain indistinguishable

#### Scenario: Manual and scheduled synchronization overlap
- **WHEN** a member starts discovery while another process holds that binding's discovery lock
- **THEN** the API returns the documented in-progress response without starting another import or discarding saved content

#### Scenario: A manual request is retried
- **WHEN** a completed synchronization request is repeated with its key
- **THEN** the original same-scope outcome is replayed, changed same-scope content is rejected, and other-scope keys disclose no resource

#### Scenario: A failed request is retried
- **WHEN** a remote import fails and the member retries with the same key after recovery
- **THEN** discovery can succeed because the failed fetch did not reserve a completed claim

#### Scenario: External reviewer reads PR content
- **WHEN** an authorized external reviewer requests saved PR files or review requirements
- **THEN** requirement text remains available and scenario content is redacted at the API boundary

