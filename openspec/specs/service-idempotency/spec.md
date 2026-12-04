---
sidebar_label: Service Idempotency
---

# Service Idempotency Specification

## Purpose

Defines the caller-facing `Idempotency-Key` contract every create/state-changing path in this service honours, so a retried request never produces a second side effect, built on
the shared durable claim mechanism defined by `service-persistence`. Key-based content verification is a separate concern from content-based duplicate detection (also defined by
`service-persistence`, applied per domain): a key match compares the retried request's content fingerprint against what the key was first claimed under, and either replays or
refuses — independent of whether the *content itself* is a duplicate of something else; a duplicate content fingerprint is rejected regardless of whether a key was supplied. See
ADR `sp-013` for the shared mechanism this spec describes and why activity recording opts out of content verification.

## Requirements

### Requirement: A create request may carry an idempotency key

Every operation that creates or otherwise changes state SHALL accept an optional `Idempotency-Key` request header. A request without the header SHALL be executed normally, with no
replay guarantee (at-most-once is not guaranteed for keyless requests). Keys SHALL be scoped per operation, so the same key value used against two different operations SHALL NOT
collide.

#### Scenario: Create without a key

- **WHEN** a create request carries no `Idempotency-Key`
- **THEN** the request SHALL be executed normally and no replay claim SHALL be recorded

### Requirement: A key match with matching content replays the original outcome

When a key matches one already recorded for that operation, and the retried request's content fingerprint matches what the key was first claimed under, the service SHALL return the
original response without executing the operation a second time and without publishing its events again. An operation MAY opt out of content verification (fingerprint `null`), in
which case every key match SHALL replay regardless of content; a domain specification that opts out SHALL state why its replay contract is not "same content back".

#### Scenario: A retried submission

- **WHEN** a client retries a request with the same key and the same content
- **THEN** the original response SHALL be returned, no second resource SHALL be created, and no event SHALL be published again

### Requirement: A key match with different content is refused as a conflict

When a key matches one already recorded for that operation, but the retried request's content fingerprint differs from what the key was first claimed under, the service SHALL
refuse the request as a `409 Conflict`
and SHALL execute nothing — this is a detectable client bug (a copied key, a request built from stale state), not a retry. The fingerprint SHALL be computed over the whole
submitted request, not an enumerated field list, so a field added later cannot silently widen what counts as "the same content" (see ADR `sp-013`). This requirement does not apply
to an operation that has opted out of content verification.

This check SHALL run only after the replay target has been confirmed to be within the caller's own scope (see
"A replay never discloses another caller's result", below) — never before it. A key that resolves to a result outside the caller's scope SHALL always be reported as the ref-free
`404` that requirement defines, regardless of whether the content fingerprint also differs; the `409` is reachable only once the caller is confirmed to be looking at their own
prior result. Checking content first would turn the mismatch into a disclosure oracle:
a caller who reuses or guesses another party's key would receive a `409` — proving the key exists — instead of the same `404` an unused key produces.

#### Scenario: A key is reused for different content

- **WHEN** a client submits a request, within its own scope, whose content fingerprint differs from what the key was first claimed under
- **THEN** the service SHALL respond `409 Conflict` and SHALL NOT execute the request

#### Scenario: A scope mismatch is reported as not-found even when content also differs

- **WHEN** a key resolves to a result outside the caller's own scope, whether or not the retried request's content fingerprint also differs from what the key was claimed under
- **THEN** the service SHALL respond `404 Not Found` per "A replay never discloses another caller's result", and SHALL NOT respond `409 Conflict`

#### Scenario: An opted-out operation replays regardless of content

- **WHEN** an operation that has opted out of content verification receives a key match
- **THEN** the service SHALL replay the original outcome regardless of whether the retried request's content differs

### Requirement: A replay never discloses another caller's result

A key is caller-supplied and not secret, so a reused or guessed key SHALL NOT disclose a result outside the requester's own scope (the project, repository, or review scope the
operation is authorized against). Authorization SHALL be checked against the request's own target before the key is resolved. When a key resolves to a result outside that target,
the service SHALL respond `404 Not Found` without echoing the resolved reference, indistinguishably from a key that was never used.

#### Scenario: Key reused across a different project scope

- **WHEN** a caller submits a request for a target they may manage but reuses a key that resolves to a result for a different project scope
- **THEN** the service SHALL respond `404 Not Found` without disclosing the other target's result

### Requirement: A concurrent request for the same key is rejected, not replayed

The key SHALL be claimed before the operation's side effect, per the shared claim mechanism in
`service-persistence`. When two requests race for the same key, the losing request SHALL receive a retryable
`409 Conflict` rather than executing or reading a not-yet-committed result; a subsequent retry SHALL observe the winner's outcome via replay.

#### Scenario: Concurrent requests with the same key

- **WHEN** two requests carrying the same key are processed concurrently
- **THEN** at most one SHALL apply, the other SHALL receive a retryable `409 Conflict`, and a retry SHALL observe the first request's outcome

### Requirement: Keys are retained at least as long as the longest duplicate window

Recorded keys SHALL be retained for the configured retention period, which SHALL be at least as long as the longest content-based duplicate-detection window in the service (see
`service-persistence`). Once a key is swept, a retry of that request is executed as a new request rather than replayed, and is then subject to whatever content-based duplicate
check the domain applies.

#### Scenario: Retry after retention

- **WHEN** a request is retried under a key that has been swept
- **THEN** the request SHALL be executed as a new request rather than replayed
