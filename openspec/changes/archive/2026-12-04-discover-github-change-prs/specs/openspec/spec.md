---
sidebar_label: OpenSpec
---

## ADDED Requirements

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
