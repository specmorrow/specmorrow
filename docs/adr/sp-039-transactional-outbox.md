# ADR sp-039: Use the transactional outbox for cross-module events

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-12-04

## Context and Problem Statement

A state change in one module and the event announcing it to other modules must not diverge. A direct in-process call or broker publish after commit can lose the event when
the process crashes between the two steps, and a call before commit can announce a change that is then rolled back. How do modules exchange events so that an event exists if
and only if its state change committed?

## Decision Drivers

* An event is published if and only if the state change it describes commits.
* A failing listener must not lose the event or block the publisher.
* No extra infrastructure beyond the application database.

## Considered Options

* Transactional outbox using the Spring Modulith event publication registry
* Publish to a message broker after commit, with no outbox
* Two-phase commit across the database and a broker

## Decision Outcome

Chosen option: "Transactional outbox using the Spring Modulith event publication registry", because it writes the event in the same transaction as the state change, needs
only the application database, and Spring Modulith already records and retries incomplete publications.

1. Cross-module events SHALL be published through Spring's `ApplicationEventPublisher` inside the publishing transaction.
2. Listeners SHALL be `@ApplicationModuleListener` (transactional, asynchronous after commit). Each listener SHALL be idempotent, because a retry can run it again.
3. Incomplete publications are resubmitted by `OutboxResubmitService` in the `common` module (`openspec/specs/service-outbox/spec.md`). Each run resubmits a bounded number of
   publications older than a minimum age, and failed runs back off exponentially. The job runs under ShedLock, so only one instance runs it at a time.
4. The `event_publication` and `shedlock` tables SHALL be owned by Liquibase (sp-016), not by Hibernate DDL.

### Positive Consequences

* A committed state change always has its event recorded.
* Retries and backoff are handled in one place for every module.

### Negative Consequences

* Events are delivered at least once, so listeners must handle duplicates.
* The registry table grows until completed publications are purged. Purging is not implemented yet.
* After a failure, delivery waits for the next resubmission run and its backoff.

## Pros and Cons of the Options

### Transactional outbox using the Spring Modulith event publication registry

* Good, because the event and the state change commit or roll back together.
* Good, because it needs no extra infrastructure.
* Bad, because delivery is at least once and needs idempotent listeners.

### Publish to a message broker after commit, with no outbox

* Good, because it is simple.
* Bad, because a crash between commit and publish loses the event.
* Bad, because it adds a broker to run.

### Two-phase commit across the database and a broker

* Good, because it is atomic across both systems.
* Bad, because it needs XA support and couples the availability of both systems.

## Links

* Applies to every module that publishes or listens to cross-module events ([sp-014](sp-014-modular-monolith.md)).
* Uses [sp-016](sp-016-liquibase-postgresql.md) for the registry and lock tables.
