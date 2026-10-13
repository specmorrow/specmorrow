# ADR sp-004: Service decomposition: one mutation service and one query service per aggregate

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-13

Technical Story: Establish one predictable service-decomposition axis for the whole service — as further domain modules (OpenSpec imports, reviews, comments, and activity) are
implemented — so the number and names of service classes are a fixed convention rather than a per-module habit.

## Context and Problem Statement

Every module exposes business operations to its controllers, schedulers and event listeners: creating a project, connecting a repository, recording a decision, listing reviews.
If each operation gets its own class, the classes a reader must find depend on how many actions an aggregate has (`ProjectCreationService`, `ProjectUpdateService`,
`ProjectMemberAdditionService`, `ProjectReadService`, …), each with its own constructor, transaction boundary and test class, and the same repository and mapper injected into
every one. If one class holds everything, it collects every unrelated concern of the module. How do we decompose service classes so that a reader knows, without searching, where the
writes and where the reads of an aggregate live?

## Decision Drivers

* Predictability — the same two class names for every aggregate, whatever its operations.
* Transaction semantics follow the class — writes are read-write transactions, reads are read-only (see [sp-018](sp-018-spring-application-conventions.md)).
* Thin controllers that depend on at most two services per aggregate.
* An honest dependency graph — shared logic is extracted to collaborators, not duplicated and not forced into a service.
* No speculative machinery — no separate read model before there is pressure for one (YAGNI).
* Testability — a service is unit-tested with only the collaborators it uses mocked (see [sp-001](sp-001-test-structure-conventions.md)).

## Considered Options

* One `<Aggregate>MutationService` and one `<Aggregate>QueryService` per aggregate.
* One service per business operation — one single-responsibility class per meaningful action, with one grouped read service per module.
* One service per aggregate holding both reads and writes.
* Command/query handlers with a separate read model.

## Decision Outcome

Chosen option: "one mutation service and one query service per aggregate", because it gives every aggregate the same two entry points, matches the read-write and read-only
transaction split, and avoids per-action classes without fusing reads and writes into one class.

The convention every module SHALL follow:

1. **One `<Aggregate>MutationService`.** Every operation that changes an aggregate (create, update, state transition, soft delete) is a public method of this one class, named for
   the business action (`create`, `addMember`, `connect`, `record`). The class is `@Service` and runs its methods in read-write transactions. A method that calls an external
   system (GitHub, a Git fetch) runs without a transaction (`propagation = NOT_SUPPORTED`), so no database transaction is held open during the call, and writes through a
   persistence collaborator whose methods are transactional (rule 4). A mutation method returns the result the caller needs, mapped by the service, and never exposes an entity
   across the module boundary.
2. **One `<Aggregate>QueryService`.** Every operation that only reads an aggregate (get, list, search, history) is a public method of this one class. The class is
   `@Transactional(readOnly = true)` and does not write, publish an event or call a mutation service.
3. **The aggregate names the pair.** `<Aggregate>` is the name of the aggregate root the operations belong to, in the module that owns it (`ProjectMutationService`,
   `ProjectQueryService`). An aggregate with no reads or no writes has only the service it needs; the other is not created empty.
4. **Collaborators stay separate.** Logic reused by more than one method, or that isolates a boundary (validation, reference minting, an external client, an event listener, a
   persistence step that needs its own transaction, a mapper), is extracted into a collaborator named for what it does, not for an entity or a CRUD verb. A collaborator is injected
   into the mutation or query service that needs it. The project access boundary (`ProjectAccessService`), idempotency (`IdempotencyClaimService`), scheduled sweeps and Modulith
   event listeners are collaborators, not mutation services.
5. **A controller depends on the services of its aggregates**, calls one method per endpoint, and holds no business logic. It passes the caller's identity and roles (subject,
   administrator, external reviewer) to the service, and the service decides what they allow. A service never depends on a controller.
6. **No separate read model.** Reads map the same entities and repositories the writes use. A projection, a denormalised read store or a separate read schema is a future,
   separately justified decision (a new ADR).
7. **A growing service is split by aggregate, not by action.** When a mutation service absorbs the operations of a second aggregate, move them into that aggregate's own pair.
   Do not split one aggregate into per-action classes.
8. **Tests follow the services.** Every public method a controller calls is covered by the endpoint integration test of its operation under `src/itest` (one class per OpenAPI
   operation, [sp-001](sp-001-test-structure-conventions.md), [sp-003](sp-003-itest-named-request-helpers.md)); that is the required coverage. A unit test is added where logic is
   worth testing below the endpoint (a collaborator, a branch an endpoint cannot reach cheaply). Unit tests of a service live in one test class per service, with a `@Nested` class
   per tested public method. A service whose behaviour the integration tests cover needs no unit-test class.

### Positive Consequences

* A reader finds the writes and the reads of any aggregate by name, without a search.
* The transaction type follows the class: no read-write transaction is opened for a read, and a read cannot write by accident.
* Fewer classes, constructors and mocks: the repository and mapper of an aggregate are injected twice, not once per action.
* A controller has at most two service dependencies per aggregate.

### Negative Consequences

* A mutation service grows as an aggregate gains actions. Rule 7 bounds it, and collaborators carry the shared logic.
* A test for one action constructs a service with the collaborators of all its actions. Keep collaborators few and build them in fixtures ([sp-008](sp-008-fixtures-in-tests.md)).
* Merging operations into one class turns calls between them into self-invocations, which bypass Spring proxies. An operation that needs its own transaction, retry or lock
  semantics stays in a collaborator.
* The rule trades per-operation single responsibility for predictability. Reviewers must keep unrelated logic out of the mutation service and in collaborators.

## Pros and Cons of the Options

### One mutation service and one query service per aggregate

* Good, because the class names are the same for every aggregate and the transaction type matches the class.
* Good, because it avoids per-action classes and their repeated dependencies.
* Good, because it needs no read model and no extra infrastructure.
* Bad, because a mutation service grows with the aggregate, so collaborators and the split rule must keep it cohesive.

### One service per business operation

* Good, because each class has a single responsibility and a single collaborator set to mock.
* Bad, because the classes of an aggregate depend on its number of actions and must be found by guessing each action's name.
* Bad, because the same repository and mapper are injected into every per-action class, and every class needs its own test class.

### One service per aggregate holding both reads and writes

* Good, because it has the fewest classes and one obvious place to look per aggregate.
* Bad, because reads and writes share one transaction default, so a read can open a read-write transaction or write by accident.
* Bad, because the class concentrates every concern of the aggregate and grows fastest.

### Command/query handlers with a separate read model

* Good, because it separates read from write intent and allows independent read scaling.
* Bad, because it needs a projection kept in sync with the write model, with no divergent read requirement to justify it.
* Bad, because one handler per command brings back the per-action class count.

## Links

* Related: [sp-001](sp-001-test-structure-conventions.md) — one test class per service, a `@Nested` class per method.
* Related: [sp-018](sp-018-spring-application-conventions.md) — services are concrete transactional `@Service` classes.
* Governs service-class decomposition only; module boundaries are enforced separately by `ModulithTest`/`ArchUnitTest` ([sp-014](sp-014-modular-monolith.md)).
