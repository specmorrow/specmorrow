# Design

## Context

`DecisionImportClassifier.classify` returns `ALREADY_IMPORTED` as soon as the record's import key (`<requirementId>|<reviewedAt>`) exists for the source, before any text matching. The carry-forward pass (`carryForward`, from `carry-forward-imported-decisions`) only picks `MATCHED` and `HISTORICAL` rows. `requirement_decision` has a unique constraint on `(project_id, import_source, import_key)` (`UQ_DECISION_IMPORT`). The imported row already holds the outcome, member, reason and original time, and its content hash says which text it was stored on.

## Goals / Non-Goals

**Goals:**
- One `carryForward` re-run makes the export's newest decisions current, also for records imported before the switch existed.
- Idempotent: a second run writes nothing.

**Non-Goals:**
- No change to imported rows. Decisions stay immutable.
- No new request field. `carryForward` covers both cases.

## Decisions

### 1. Already-imported rows carry their imported decision

When a record is `ALREADY_IMPORTED` because of a stored row (not a duplicate within the same export), the classifier loads that row by import key and keeps it on the result row. The carry-forward pass adds such a row to the per-ID pool when the stored decision's content hash differs from the current hash and its own `carried_from_hash` is null. The original time comes from the record, as for the other rows, so the newest-record rule is unchanged.

Alternative: classify already-imported records again as if they were new. Rejected: it would repeat mapping and membership checks for decisions that are already attributed, and the result would hide that the record had been imported.

### 2. The copy uses the key `<key>|carried`

The copy is a new `requirement_decision` on the current anchor with the stored row's decision, `decided_by`, reason, source, original time and external actor name. Its `carried_from_hash` is the stored row's content hash, and its import key is `<key>|carried`. The unique constraint then holds, and the next run's lookup of `<key>|carried` marks the record as done.

Alternative: update the stored row's hash in place. Rejected: decisions are immutable, and the audit trail would lose the event on the reviewed text.

### 3. No second thread

The stored change request already opened its thread on the reviewed text, and that thread is outdated against the current text. The copy opens no thread, so one review comment never becomes two threads.

### 4. Results

The preview keeps `ALREADY_IMPORTED` and sets `carriedForward` on rows that would be copied. The commit reports those rows `IMPORTED` with `carriedForward`. Other `ALREADY_IMPORTED` rows keep `carriedForward` false.

## Risks / Trade-offs

- [One lookup per already-imported record] → One indexed query each, at most 5000 per request. Acceptable for an administrator batch.
- [The copy's event time is the commit time, not the original import time] → The original time stays in `externalDecidedAt`, as for every import (SP-RV-0022).
- [Activity shows two events for one external decision: the history event and the copy] → They differ by `current` and `carriedForward`, and only the copy counts as the current outcome.

## Migration Plan

No schema change. Deploy the backend, then preview the real export with `carryForward` and commit it.
