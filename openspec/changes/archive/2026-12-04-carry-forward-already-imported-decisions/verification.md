# Verification (2026-10-19)

| Scenario | Test |
| --- | --- |
| SP-RV-0034 Carry forward an earlier import; Preview an earlier import; Earlier import on current wording; Run the carry forward again; Carried-forward earlier change request | `ImportDecisionsTest` › importDecisions with carryForward after an earlier import › Should copy an earlier import on old text to the current text once… |
| SP-RV-0034 Specmorrow decision wins over an earlier import | › Should leave an earlier import alone when a member decided the current text later |
| Selection pool (design decision 1): old text, current text, already carried | `DecisionImportClassifierTest` › carryForward › Should copy an earlier import on old text… |

- `openspec validate carry-forward-already-imported-decisions --strict`: valid.
- `./gradlew check integrationTest`: passes; 294 tests, 0 failures.
- No API, schema or frontend change, so `npm test` and `npm run build` were not rerun.
- Not done: task 3.2, preview of the real export with `carryForward` on backend 5002 (needs a fresh admin token in `build/decision-import.http`, and a backend restart to load this code).
