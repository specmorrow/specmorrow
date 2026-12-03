---
sidebar_label: Project
---

## MODIFIED Requirements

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
