# Tasks

## 1. Decision

- [x] 1.1 Archive `carry-forward-imported-decisions` (task 5.2 may stay open), then amend ADR `sp-033` so carrying forward also covers decisions imported before the switch; verify the ADR states the `|carried` key and the no-second-thread rule.

## 2. Import

- [x] 2.1 Add a lookup of the stored decision by project, source and import key, keep it on `ALREADY_IMPORTED` rows, and add those rows to the carry-forward pool when their hash differs from the current hash and they are not carried themselves; verify with unit tests in `DecisionImportClassifierTest` for an earlier import on old text, one on current text, and one already carried.
- [x] 2.2 Write the copy with the current anchor, the stored decision's fields, `carried_from_hash` and the `<key>|carried` import key, without a thread; return `carriedForward` on preview and commit rows. Verify every SP-RV-0034 scenario with endpoint tests in `ImportDecisionsTest`.

## 3. Verification

- [x] 3.1 Run `openspec validate carry-forward-already-imported-decisions --strict`, `./gradlew check` and `./gradlew integrationTest`; record the results in `verification.md`.
- [ ] 3.2 With a fresh admin token, preview the real export with `carryForward` on backend 5002 and report the count of carried-forward records before committing.

## Workflow follow-up

- Sync SP-RV-0034 into `openspec/specs/review/spec.md` and archive the change.
