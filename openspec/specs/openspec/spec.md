---
sidebar_label: OpenSpec
---

# openspec Specification

## Purpose
TBD - created by archiving change connect-github-baseline. Update Purpose after archive.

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
