## Context

An imported note lands in two places. The reason goes to `requirement_decision.reason`. For a change request, `ChangeRequestThreadMutationService` also writes it as the thread's opening message in `change_request_message.body`, and an author response becomes a reply in the same column. All four columns, main and `_audit`, are `VARCHAR(2000)`, and the import classifier mirrors that limit (`DecisionImportClassifier.TEXT_LENGTH`). The import request schema already accepts notes up to 20000 characters.

## Goals / Non-Goals

**Goals:**

- Import notes up to 20000 characters in full.

**Non-Goals:**

- Raising interactive limits for decisions, replies, discussions or status notes. They stay at 2000 in the request schemas and specs.
- Widening other `VARCHAR(2000)` columns: `requirement`, `quote`, `suggestion`.

## Decisions

### 1. `TEXT`, not a larger `VARCHAR`

PostgreSQL stores `TEXT` and `VARCHAR(n)` the same way, so the column needs no length of its own. The limit is enforced where it belongs: the request schemas (sp-015) and the classifier (sp-006). The codebase already maps long text as `@Column(columnDefinition = "TEXT")` (`ChangeRequestThread.requestedText`, `OpenSpecSnapshotFile`). Rejected alternative: `VARCHAR(20000)`. It duplicates the API limit in the schema, and any later change would need another migration.

### 2. One changeset per column

sp-016 requires one DDL change per changeset, so `v1.13.xml` holds four `modifyDataType` changesets, one for each main and audit column. Widening `VARCHAR` to `TEXT` is a catalogue-only change in PostgreSQL, so existing rows are not rewritten.

### 3. Import limit is 20000

The classifier limit follows the import schema's `maxLength: 20000`, so a note that passes schema validation is never rejected again as `INVALID` for its length. Bean Validation still rejects longer notes with 400 before classification.

## Risks / Trade-offs

- [Rollback to the previous application with `ddl-auto: validate`] → Hibernate validates the type family, not the length, so the old `length = 2000` mapping still validates against `TEXT`. No drop is involved, so sp-021 does not apply.
- [Long imported notes in the UI] → The reason and the thread message already render as wrapped text. The browser check in the tasks confirms that a 5000-character note stays readable.
