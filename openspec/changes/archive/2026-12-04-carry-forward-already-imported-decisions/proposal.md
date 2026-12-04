# Proposal

## Why

The review export was committed before `carryForward` existed: the local database already holds 1645 imported decisions, most of them on earlier wording. Re-running the import with `carryForward` classifies those records `ALREADY_IMPORTED`, and the carry-forward pass (SP-RV-0032) only considers records that are not imported yet. The baseline therefore stays mostly pending, which is exactly what `carry-forward-imported-decisions` was meant to fix.

## What Changes

- With `carryForward`, a record that is `ALREADY_IMPORTED` also takes part in the SP-RV-0032 selection when its imported decision is on text other than the requirement's current text.
- When such a record is its requirement ID's newest, the import writes one new decision on the current text. The new decision copies the imported one (outcome, member, reason, source, original time), sets `carried_from_hash` to the imported decision's hash, and uses the import key `<key>|carried`.
- The imported decision on earlier text stays unchanged as history.
- The preview marks the record `carriedForward`, and the commit reports it `IMPORTED` with `carriedForward`.
- A second run finds the `|carried` key and carries nothing again.
- A carried-forward change request opens no second thread. The thread opened at the first import stays on the reviewed text and already shows as outdated.
- Decisions recorded in Specmorrow, and imports with an equal or later original time, on the current text still win (`ALREADY_DECIDED`).
- ADR `sp-033` is updated to cover decisions that were already imported.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `review`: adds SP-RV-0034 (carry forward decisions that were already imported). SP-RV-0032 and SP-RV-0033 keep their text; SP-RV-0034 widens the records they apply to.

## Impact

- Backend: `DecisionImportClassifier` (selection pool and the existing imported row), `RequirementDecisionMutationService` (copy write without a thread), and a repository lookup by import key.
- No API, schema or frontend change. Reads already return `carriedForward` (SP-RV-0033).
- Docs: ADR `sp-033` amended.
- Builds on `carry-forward-imported-decisions`, which should be archived first so SP-RV-0032 and SP-RV-0033 are in the main spec.
