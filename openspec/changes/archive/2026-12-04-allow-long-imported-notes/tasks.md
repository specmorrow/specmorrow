## 1. Schema

- [x] 1.1 Add `v1.13.xml` with one `modifyDataType` changeset to `TEXT` for each of `requirement_decision.reason`, `requirement_decision_audit.reason`, `change_request_message.body` and `change_request_message_audit.body`, and include it in `changelog.xml`
- [x] 1.2 Map `RequirementDecision.reason` and `ChangeRequestMessage.body` with `columnDefinition = "TEXT"`

## 2. Import

- [x] 2.1 Raise `DecisionImportClassifier.TEXT_LENGTH` to 20000
- [x] 2.2 Unit test in `DecisionImportClassifierTest`: a 20000-character note is classified normally, and a 20001-character note is `INVALID`
- [x] 2.3 Integration test in `ImportDecisionsTest`: committing a `change_requested` record with a 5000-character note stores the whole note as the decision reason and the thread's opening message (scenario "Note longer than an interactive reason")

## 3. Verify

- [x] 3.1 Run `openspec validate allow-long-imported-notes`, `./gradlew check` and `./gradlew integrationTest`
- [ ] 3.2 Restart the local backend so v1.13 runs, preview the real export again, and confirm `PB-IS-0007`, `PB-PC-0011` and `UW-QT-0032` are no longer `INVALID`
- [ ] 3.3 Browser check: a 5000-character imported note reads correctly on the requirement page and in its change-request thread
