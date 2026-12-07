# ADR sp-044: Integration tests go through the API and roll back; a mapper is never mocked

* Status: proposed
* Deciders: @mdasberg
* Date: 2026-12-08

Technical Story: Some integration tests delete the rows they committed by hand (`SpecIndexTest`), and some service tests mock the MapStruct mapper (`ProjectMutationServiceTest`, `ProjectQueryServiceTest`).

## Context and Problem Statement

A test that commits needs cleanup code, leaves rows when it fails, and makes later tests depend on what it left. A test that stores entities through the repository tests the persistence, not the behaviour a caller sees. A mocked mapper tests that the service calls the mapper, not that the request becomes the entity, and a field the mapper forgets goes unnoticed.

## Decision Outcome

* An integration test SHALL call the API through its named request helper (sp-003) and, to show what was stored, read the entity after the call (a repository query, or SQL on the same connection) and assert on it. A repository-level integration test of an entity SHALL NOT be written; what it asserts is asserted after the API call.
* An integration test extends `BaseIntegrationTest` and is rolled back with its test (`@Transactional` on the test class). `BaseIntegrationTest` calls the API through `MockMvc` on the test's own thread, so the rollback covers what the call wrote. A test SHALL NOT delete its own data, and a cleanup extension SHALL NOT be written.
* A test that needs a commit may leave `@Transactional` with `Propagation.NOT_SUPPORTED`: a constraint violation, which the database raises at flush, a simultaneous request, and an event that is applied after commit (the transactional outbox, sp-039). Such tests are kept apart from the rolled-back ones in their own class, which says why it commits, and each uses a value of its own (a random identifier) so a row it leaves clashes with no other test or run. The rolled-back tests set up directly what the after-commit step would have applied.
* A MapStruct mapper SHALL NOT be mocked in a unit test. The test uses the generated mapper (`Mappers.getMapper(...)`), so the mapping is part of what the test shows (sp-001).

## Consequences

* Good, because most tests leave nothing behind and need no cleanup.
* Good, because a field a mapper forgets fails a service test.
* Bad, because a test that commits leaves rows in the test database, and its class must say why it commits.
* Bad, because the existing integration tests commit. Putting `@Transactional` on `BaseIntegrationTest` made 247 of 337 fail on 2026-12-08, because their flows depend on committed state (membership removal, soft deletion, access checks after a change). So `BaseIntegrationTest` stays non-transactional, a new test class opts in with `@Transactional`, and an existing class is moved over when it is next touched, with the failures it shows fixed in the test.
* The project service tests no longer mock `ProjectMapper`; they use the generated mapper.

## Mechanical test

None yet. Review checks for a `@Mock` of a `*Mapper`, a cleanup extension, and a repository-level `*PersistenceTest`.

## Links

* [sp-001: Test structure conventions](sp-001-test-structure-conventions.md)
* [sp-003: Integration tests: wrap every HTTP call in a named request helper](sp-003-itest-named-request-helpers.md)
* [sp-008: Fixtures in tests](sp-008-fixtures-in-tests.md)
* [sp-039: Transactional outbox](sp-039-transactional-outbox.md)
