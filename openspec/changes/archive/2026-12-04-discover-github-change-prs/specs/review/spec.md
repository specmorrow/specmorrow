---
sidebar_label: Review
---

## ADDED Requirements

### Requirement: `SP-RV-0004` PR decisions remain scoped to their source

The system SHALL let authorized project members inspect and record decisions on saved active PR change requirements using existing outcomes, validation, idempotency and summary rules. A PR anchor SHALL include project, repository, PR identity, normalized path, exact requirement heading and section content hash. Separate PRs and baseline sources SHALL NOT share decisions by inferred path/content equality. Unchanged requirement sections within one PR SHALL retain outcomes across head revisions; changed sections SHALL become pending while retaining prior events. Current decisions SHALL require the latest successfully imported open PR revision; obsolete, closed/merged or disconnected-source revisions SHALL remain readable but reject writes with non-disclosing 404. Eligibility SHALL reflect the last successful observed GitHub state, identified by its synchronization time.

#### Scenario: Two PRs contain identical requirements
- **WHEN** a member approves an anchor in one PR whose path and content also exist in another PR and main
- **THEN** only that PR's outcome changes and the other source outcomes remain independent

#### Scenario: A PR head changes
- **WHEN** a new imported head changes one requirement section and leaves another unchanged
- **THEN** the changed requirement becomes pending, the unchanged requirement retains its outcome, and old events remain available

#### Scenario: Historical revision receives a decision request
- **WHEN** a member submits an outcome for an obsolete revision, a PR observed as closed or merged, or a disconnected source
- **THEN** the write returns non-disclosing 404 without adding an event and authorized historical reads remain available
