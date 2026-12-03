---
sidebar_label: OpenSpec
---

## ADDED Requirements

### Requirement: `SP-O-0010` A project can enable the requirements check

A project's owner, or a caller with the `ADMIN` role, SHALL be able to enable or disable the requirements check (`SP-RV-0065`) for the project's GitHub connection. It SHALL be disabled for new and existing connections. The connection SHALL show whether it is enabled. Enabling it SHALL publish check runs on every open PR without waiting for a push. Disabling it SHALL complete every check run the project has left in progress as `neutral` with "Specmorrow check disabled", and SHALL stop new check runs. Other members SHALL NOT be able to change it.

#### Scenario: Owner enables the check
- **WHEN** the project owner enables the requirements check while PRs are open
- **THEN** the connection shows it enabled and every open PR gets a check run

#### Scenario: Member without rights
- **WHEN** an assigned member who is not the owner and lacks `ADMIN` tries to enable it
- **THEN** 403 is returned and the setting is unchanged

#### Scenario: Check disabled
- **WHEN** the owner disables the requirements check while PR 42's check run is in progress
- **THEN** PR 42's check run completes `neutral` with "Specmorrow check disabled", and no new check runs are published

### Requirement: `SP-O-0011` Synchronization records Git provenance

When it saves a default-branch snapshot, the system SHALL record each PR of the same repository whose verified merge commit (as in `SP-RV-0061`) the snapshot contains. For each open PR head it saves, and again for every open PR after each default-branch synchronization, it SHALL record the PR's base snapshot: the newest saved default-branch snapshot of the same repository whose source commit the head contains. Both SHALL be computed from Git history during synchronization. When Git history cannot be read, the system SHALL record the fact as unresolved and retry at the next synchronization, and SHALL NOT record it as "not contained". Reads and decisions SHALL use only recorded provenance.

#### Scenario: Merge recorded
- **WHEN** PR 42 merges and the default branch is synchronized at a commit that contains its merge commit
- **THEN** the new snapshot records PR 42 as merged into it

#### Scenario: Base snapshot recorded
- **WHEN** PR 50 is synchronized and its head contains the source commit of snapshot S but not of any newer snapshot
- **THEN** PR 50's head records S as its base snapshot

#### Scenario: Git history unavailable
- **WHEN** Git history cannot be read during synchronization
- **THEN** the affected facts are recorded as unresolved, earlier recorded facts are kept, and the next synchronization retries them

### Requirement: `SP-O-0012` Discovery isolates a failing PR

When one PR cannot be imported (its file list exceeds GitHub's limit, its head moves during discovery, or its content fails validation), PR discovery SHALL record an error for that PR and SHALL still publish every other PR. Only a failure to enumerate the repository's open PRs SHALL fail the whole discovery. A PR that is closed or merged SHALL have its final state recorded once, and SHALL NOT be requested from GitHub again on later synchronizations.

#### Scenario: One PR too large
- **WHEN** PR 80 changes more files than GitHub lists and PR 42 is a normal PR change
- **THEN** PR 42 is published, and PR 80 shows an error

#### Scenario: Closed PR settled once
- **WHEN** PR 30 was closed and its final state recorded
- **THEN** later synchronizations make no GitHub request for PR 30

### Requirement: `SP-O-0013` The PR sweep synchronizes a moved default branch

Each scheduled PR discovery run SHALL read the default branch's head commit. When it differs from the newest saved snapshot's source commit, the run SHALL synchronize the default branch as a manual refresh would (`SP-O-0002`). A failure SHALL be reported as a manual refresh failure is (`SP-O-0003`).

#### Scenario: Merge picked up without a manual refresh
- **WHEN** PR 42 merges and nobody refreshes the project
- **THEN** within one sweep the default branch is synchronized and `add-profile` on the default branch shows PR 42's outcomes
