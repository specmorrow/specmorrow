## MODIFIED Requirements

### Requirement: `SP-RV-0018` Import records are read from the review artifact format

A record SHALL carry:

- a requirement ID;
- a status: `approved`, `rejected`, `change_requested` or `decision_pending`;
- `reviewedBy` and `reviewedAt`;
- optionally a note, a content hash, a response and a resolution.

A record with no status or `decision_pending` has no decision yet and SHALL be classified `SKIPPED_NO_DECISION`. Other records missing a required field, with an unknown status, or with a note or response note over 20000 characters SHALL be `INVALID`. A note within that limit SHALL be imported in full.

#### Scenario: Record without a status

- **WHEN** a record has no status
- **THEN** it is classified `SKIPPED_NO_DECISION` and nothing is imported for it

#### Scenario: Missing reviewer

- **WHEN** a record with a status has no `reviewedBy`
- **THEN** it is classified `INVALID`

#### Scenario: Note longer than an interactive reason

- **WHEN** a `change_requested` record has a note of 5000 characters
- **THEN** it is not `INVALID`, and its commit stores the whole note as the decision's reason and as the opening message of the change-request thread

#### Scenario: Note over the import limit

- **WHEN** a record has a note of 20001 characters
- **THEN** it is classified `INVALID`
