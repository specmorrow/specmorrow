# ADR sp-046: Uniqueness is enforced by a database constraint, not by a check before the write

* Status: proposed
* Deciders: @mdasberg
* Date: 2026-12-08

Technical Story: A uniqueness rule can be kept by a query before the insert, by catching the violation and translating it, by retrying, or by the database constraint alone. Only the constraint holds under concurrent writes.

## Context and Problem Statement

A rule that two records never share a value (a project name for an owner, a pull request approval for a head commit) can be kept by a query before the insert, by catching the violation and translating it, by retrying, or by the database constraint alone. A check before the write is not safe under concurrency: two requests both pass it and both insert, so the constraint is needed anyway, and the check, the translation and the retry are code for a case the constraint already covers.

## Decision Outcome

Chosen option: "the database constraint alone", because it is the only check that holds under concurrent writes, and it needs no service code.

* A uniqueness rule SHALL be a unique constraint or index in Liquibase (sp-016), named in the existing style `UQ_<TABLE>_<COLUMNS>` (for example `UQ_CR_THREAD_NUMBER`).
* A mutation service SHALL NOT query for an existing row before it inserts one only to keep a uniqueness rule, and SHALL NOT retry a write that violated a constraint.
* A service SHALL NOT catch a `DataIntegrityViolationException` to translate it into a specific exception. One exception: a get-or-create where the losing request must continue with the row the winner stored (an idempotency claim, a snapshot or proposal persisted by a concurrent request). It catches the violation, reads the winner's row, and says in a comment which constraint it relies on.
* A service SHALL use `repository.save`. It SHALL NOT use `saveAndFlush`, or `flush`, to bring a violation forward or to read a generated value. A value the entity needs before commit is minted at persist (the `internalRef`, by `@SequencedId`). Two uses of a flush are allowed, each with a comment saying why: inside a get-or-create, so the violation surfaces where the `catch` can resolve it, and where write order matters (a soft-delete that must reach the database before an insert under a unique constraint).
* A violation that is not resolved as above surfaces when the transaction commits and is answered as 409 without echoing the stored data. A requirement states the conflict as business behaviour (sp-038).
* A test of the rule asserts the constraint name at the repository level, and the 409 at the API level (sp-044).

## Consequences

* Good, because the rule holds when two requests race.
* Good, because a service holds no check, translation or retry code for a case the constraint covers.
* Bad, because one handler answers every violation the same way; a caller cannot tell which constraint it hit. A rule that needs its own message needs its own decision.
* Bad, because existing code does not follow it yet:
  * `IdempotencyClaimService` and `ChangeRequesterMutationService` use `saveAndFlush`. Both are allowed uses; `ChangeRequesterMutationService` still needs the comment.
  * `OpenSpecSnapshotPersistenceService`, `ChangeProposalClaimService` and `IdempotencyClaimService` catch `DataIntegrityViolationException`. These are get-or-create races and fit the exception above.
  * No module advice answers an unresolved violation as 409 yet.
  * Existing code is aligned as it is next touched, not in a sweep.

## Mechanical test

None yet. Review checks that no service holds an `exists*` query before a save to keep uniqueness, a catch of `DataIntegrityViolationException` outside a get-or-create, or a retry around a save.

## Links

* [sp-013: Idempotency-key content verification via a shared claim service](sp-013-idempotency-key-content-verification.md)
* [sp-016: Liquibase conventions](sp-016-liquibase-postgresql.md)
* [sp-038: Requirements state business behaviour, not the API](sp-038-requirements-state-business-behaviour.md)
* [sp-044: Integration tests go through the API and roll back; a mapper is never mocked](sp-044-integration-tests-go-through-the-api-and-roll-back.md)
