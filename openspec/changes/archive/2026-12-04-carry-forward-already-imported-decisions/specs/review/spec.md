## ADDED Requirements

### Requirement: `SP-RV-0034` Carry forward decisions that were already imported

With `carryForward`, an `ALREADY_IMPORTED` record whose imported decision is on text other than the current text SHALL join the `SP-RV-0032` selection. If it is newest, one copy of that decision SHALL be written on the current text, marked carried forward from the imported decision's hash. The imported decision SHALL stay unchanged. No second thread SHALL open. A copy SHALL be written at most once per record.

#### Scenario: Carry forward an earlier import

- **WHEN** an administrator commits with `carryForward` an export whose newest record for a requirement was imported before on earlier wording
- **THEN** the record is `IMPORTED` and carried forward, the requirement's current outcome is that decision, and the earlier imported event stays in the audit trail on earlier content

#### Scenario: Preview an earlier import

- **WHEN** an administrator previews that export with `carryForward`
- **THEN** the record is `ALREADY_IMPORTED`, marked carried forward, and nothing is written

#### Scenario: Earlier import on current wording

- **WHEN** the newest record's imported decision is on the current text
- **THEN** it is `ALREADY_IMPORTED`, not carried forward, and nothing is written

#### Scenario: Run the carry forward again

- **WHEN** the same export is committed with `carryForward` a second time
- **THEN** the record is `ALREADY_IMPORTED` without carried forward, and no further decision is written

#### Scenario: Carried-forward earlier change request

- **WHEN** the carried record is a change request whose thread was opened at its first import
- **THEN** no new thread is opened and the existing thread stays outdated on the reviewed text

#### Scenario: Specmorrow decision wins over an earlier import

- **WHEN** a member decided the current text after the record's original time
- **THEN** the record stays `ALREADY_IMPORTED` without carried forward, and nothing is written
