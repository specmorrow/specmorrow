## Why

The review artifact lets reviewers write notes of any length. The real export has three change requests whose notes are 2013, 5689 and 2287 characters long (`PB-IS-0007`, `PB-PC-0011`, `UW-QT-0032`). The import classifies every record with a note over 2000 characters as `INVALID`, so those reviews cannot be imported without cutting the reviewer's words. The 2000 limit comes from the `VARCHAR(2000)` columns, not from a product decision about imported text.

## What Changes

- Store decision reasons and change-request message bodies as unbounded `TEXT`, in the main and Envers audit tables.
- Raise the import's note limit from 2000 to 20000 characters, the same limit the import request schema already enforces on `note` fields.
- Interactive limits stay at 2000: recording a decision, replying, starting a discussion and status notes are unchanged.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `review`: `SP-RV-0018` marks a record `INVALID` when a note is over 20000 characters instead of over 2000.

## Impact

- Liquibase: new `v1.13.xml` changing `requirement_decision.reason`, `requirement_decision_audit.reason`, `change_request_message.body` and `change_request_message_audit.body` to `TEXT`.
- Entities: `RequirementDecision.reason` and `ChangeRequestMessage.body` mapped as `TEXT`.
- `DecisionImportClassifier.TEXT_LENGTH` becomes 20000.
- No OpenAPI change: the import schema already allows 20000, and interactive request schemas keep 2000.
