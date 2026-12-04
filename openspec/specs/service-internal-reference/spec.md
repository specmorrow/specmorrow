---
sidebar_label: Service Internal Reference
---

# Service Internal Reference Specification

## Purpose

Defines how an entity gets a server-generated, structured, stable external identifier — the `internalRef` — used everywhere outside the service (URLs, events, cross-service
references) instead of exposing the database primary key directly.

## Requirements

### Requirement: Internal references are server-generated and stable

The system SHALL generate an entity's `internalRef` server-side. It MUST NOT be supplied by the caller. Each reference SHALL be unique and stable — it never changes for the
lifetime of the record — and is the external handle used in URLs, events, and cross-service references.

#### Scenario: Reference is minted by the system

- **WHEN** an entity is created
- **THEN** the system assigns a unique internal reference and returns it in the response

#### Scenario: Caller-supplied reference is ignored

- **WHEN** a create request includes an internal reference field
- **THEN** the system ignores it and mints its own

#### Scenario: Reference never changes

- **WHEN** an entity is modified, suspended, or otherwise updated after creation
- **THEN** its `internalRef` is unchanged

### Requirement: Reference format is a structured, checksummed URN

The `internalRef` SHALL be a concatenation of, in order: a `ReferenceType`
code identifying the entity kind, an `InitiatorType` code identifying whether the record originated externally or internally, the creation date as `yyMMdd` (UTC), the entity's
numeric identifier zero-padded to 9 digits (if the identifier exceeds 999,999,999, the right-most 9 digits are used), and a 3-digit check digit. A service spanning multiple
business domains MAY prepend a `DomainType` code before the `ReferenceType` code. The check digit SHALL be computed as a well-defined, deterministic hash of the concatenation of
every preceding component, reduced modulo 999 and zero-padded to 3 digits, so that any single-character transcription error is very likely to change the check digit. The digit is a
stable hash, not an error-detecting checksum: it gives no guarantee of catching single-digit or transposition errors the way a Damm or Verhoeff digit would. Replacing it is a
breaking change and MUST NOT be done in place — validation recomputes the digit, so every already-issued reference would become malformed, and a malformed reference is deliberately
indistinguishable from an unknown one, meaning lookups would return `404 Not Found` rather than failing loudly. A change requires accepting both algorithms during a transition.

Right-truncating the identifier past 999,999,999 means references stop being distinct beyond that point. Because `internal_ref` is unique, that surfaces as a failed insert rather
than as two entities sharing a reference; the ceiling MUST be raised (a longer identifier field, and therefore a longer reference)
before any entity's identifiers approach it.

`ReferenceType` and `InitiatorType` codes SHALL be assigned per entity kind and per initiator respectively (each a small integer, e.g. `PROJECT=10`,
`OPENSPEC_CHANGE=20`, `REVIEW=30`, `COMMENT=40`, `ACTIVITY=50`, `REQUIREMENT=60`, and `DECISION=70` for reference types, and
`EXTERNAL=10`, `INTERNAL=20` for initiator types) and MUST be kept in sync with any other service that mints or parses references for the same entity kinds.

#### Scenario: Project reference matches the documented layout for a known input

- **WHEN** a project with identifier `1`, created at `2020-01-01T00:00:00Z`, `ReferenceType=PROJECT`, and `InitiatorType=EXTERNAL` has its reference calculated
- **THEN** the resulting `internalRef` begins with the numeric codes assigned to `PROJECT` and `EXTERNAL`, contains the UTC creation date and zero-padded identifier, and ends with
  the deterministic check digit

#### Scenario: Identifier longer than 9 digits is right-truncated

- **WHEN** an entity's numeric identifier exceeds 999,999,999 (e.g. `11000000001`)
- **THEN** the reference uses only the right-most 9 digits of the identifier, and is otherwise identical to the reference computed for the truncated value

### Requirement: Reference is assigned only once the identifier and creation date are known

The system SHALL NOT assign `internalRef` until the entity's numeric identifier and creation date are both determined, because the reference derives from both. The system MAY
determine the identifier before or after the row is written (e.g. a database sequence fetched pre-insert, or an auto-increment identity known only post-insert) — either is
acceptable, as long as `internalRef` is not computed before both values are fixed. A create operation SHALL NOT be considered complete until the reference has been assigned and
included in the response, and SHALL NOT return a row missing its `internalRef`.

#### Scenario: Reference is unavailable before the identifier is fixed

- **WHEN** an entity is being created but its identifier has not yet been determined
- **THEN** the system has not yet computed its `internalRef`

#### Scenario: Create response always carries the assigned reference

- **WHEN** a create operation completes successfully
- **THEN** the response includes the entity's assigned `internalRef`

### Requirement: The surrogate primary key never leaves the service

Every entity SHALL have two identifiers: a surrogate primary key, used only to relate rows inside this service, and the `internalRef`, used everywhere outside it. The surrogate key
SHALL NOT appear in any outbound artefact — not in a URL or path parameter, a request or response body, an error detail, an event payload, a
`Location` header, an `ETag`, a sort parameter, or a pagination cursor. Where an identifier is needed outside the service, it SHALL be the `internalRef`. A reference to an entity
owned by another domain SHALL likewise be carried as *that* domain's public reference, never as a key of this service's own.

The reason is that an exposed key becomes a contract: consumers store it and link by it, after which rows cannot be renumbered, the id-generation strategy cannot change, and the
value — dense and sequential, unlike a checksummed reference — invites enumeration. This SHALL be enforced mechanically rather than by review (see ADR sp-011: no DTO field named or
serialised as `id`, and no path or query parameter named `id`).

#### Scenario: A response carries the reference, not the key

- **WHEN** a caller reads any entity
- **THEN** the response identifies it by its `internalRef` and contains no property holding the surrogate primary key

#### Scenario: A resource is addressed by its reference

- **WHEN** a caller addresses a single entity, or a sub-resource of one
- **THEN** the path parameter is that entity's `internalRef`, and no endpoint accepts the surrogate primary key as a path or query parameter

#### Scenario: A cross-domain link uses the other domain's reference

- **WHEN** an entity records a reference to something owned by another domain
- **THEN** it stores and returns that domain's public reference, and does not treat it as a key of its own

### Requirement: Reference is predictable, not a secret

The `internalRef` SHALL NOT be treated as opaque and SHALL NOT be relied upon as a capability or secret, because it embeds the entity's primary key and creation date in a fixed,
documented layout. Authorization and access control MUST be enforced independently of whether a caller can guess or enumerate a valid reference — knowledge of a well-formed
`internalRef`
alone MUST NOT grant access to the entity it identifies.

#### Scenario: Guessing a reference does not grant access

- **WHEN** a caller constructs a syntactically valid `internalRef` for an entity they are not authorized to access
- **THEN** the system still enforces the caller's authorization and does not disclose the entity based on the reference alone

### Requirement: Lookup by internal reference

The system SHALL support looking up an entity by its `internalRef`. A reference that does not match any stored entity SHALL result in a
"not found" outcome (e.g. `404 Not Found`). A malformed reference — wrong length, non-numeric where a digit is expected, or a check digit that does not match the recomputed value —
SHALL be treated the same as an unknown reference: the system SHALL NOT distinguish "malformed" from "well-formed but absent" in its response, so a malformed reference cannot be
used as a probe to learn about valid reference formats or existing identifiers.

#### Scenario: Unknown reference returns not found

- **WHEN** a caller looks up an entity by an internal reference that does not exist
- **THEN** the system returns `404 Not Found`

#### Scenario: Malformed reference is treated the same as unknown

- **WHEN** a caller looks up an entity by a reference with an invalid length or an incorrect check digit
- **THEN** the system returns `404 Not Found`, the same as for a well-formed but absent reference
