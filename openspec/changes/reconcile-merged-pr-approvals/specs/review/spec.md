---
sidebar_label: Review
---

## ADDED Requirements

### Requirement: `SP-RV-0061` Show merged PR approvals on baseline specifications

The system SHALL show a current Specmorrow approval from either PR layout on the resulting baseline requirement once its merge and matching reviewed text are verified. The spec SHALL identify the reviewer, approval time and source PR.

#### Scenario: Approved change reaches the spec
- **WHEN** a merged change's approved requirement appears in the synchronized baseline with its reviewed text
- **THEN** the spec shows the approval and its provenance once across repeated refreshes

#### Scenario: Active change is archived later
- **WHEN** a subsequent archive applies the merged change's approved wording to the baseline
- **THEN** the resulting requirement shows the original approval

#### Scenario: Approval does not cover the baseline text
- **WHEN** the PR closes unmerged or its approved wording changes before merge
- **THEN** the baseline omits that PR approval

### Requirement: `SP-RV-0062` Preserve approvals when a PR archives a reviewed change

When an updated head of the same open PR moves a reviewed change into the archive, Specmorrow SHALL retain each current approval on the corresponding unchanged requirement, including its original reviewer and approval time. The retained approval SHALL remain eligible for display on the resulting baseline requirement after merge.

#### Scenario: An approved change moves to the archive before merge
- **WHEN** a member approves a requirement and a later head of the same PR archives the change with identical requirement text
- **THEN** the archived requirement still shows the original approval before merge and requires no second review

#### Scenario: Archival also edits a reviewed requirement
- **WHEN** the archive move preserves one approved requirement and changes another approved requirement's wording
- **THEN** the unchanged requirement stays approved and the edited requirement returns to pending with its earlier approval available in history
