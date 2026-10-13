---
sidebar_label: Service Persistence
---

# Service Persistence Specification

## Purpose

JPA persistence setup, Liquibase-managed schema baseline, and the shared base-entity/audit conventions every persistent entity builds on.

## Requirements

### Requirement: JPA repositories with revision auditing

The system SHALL enable JPA repositories under the `com.specmorrow` base package using `EnversRevisionRepositoryFactoryBean`, so entities can expose revision history.

#### Scenario: Repository bean creation

- **WHEN** the application context starts
- **THEN** all Spring Data repository interfaces under `com.specmorrow` are backed by an Envers-aware repository factory

### Requirement: Entity auditing metadata

The system SHALL populate `@CreatedBy`/`@LastModifiedBy`-style auditing fields using the authenticated user's name, falling back to a system identity for non-request contexts.

#### Scenario: Authenticated write

- **WHEN** an auditable entity is persisted or updated during an authenticated request
- **THEN** the auditor field is set to the current `Authentication#getName()`

#### Scenario: Asynchronous or unauthenticated write

- **WHEN** an auditable entity is persisted with no authentication present in the security context
- **THEN** the auditor field is set to `specmorrow`

### Requirement: HikariCP datasource from Spring datasource properties

The system SHALL construct its `DataSource` from `spring.datasource.*` properties combined with `spring.datasource.hikari.*` overrides, rather than relying on Spring Boot's default
datasource auto-configuration bean.

#### Scenario: Application startup

- **WHEN** the application context starts
- **THEN** a single `DataSource` bean is built via `DataSourceProperties#initializeDataSourceBuilder()` configured with the declared JDBC type and Hikari properties

### Requirement: Liquibase migrations gated per profile

The system SHALL only run Liquibase migrations automatically when `spring.liquibase.enabled` is `true` for the active profile; the base configuration disables it by default.

#### Scenario: Default profile

- **WHEN** the application runs without the `dev` or `init` profile active
- **THEN** `spring.liquibase.enabled` is `false` and no migrations run automatically on startup

#### Scenario: Dev or init profile

- **WHEN** the application runs with the `dev` or `init` profile active
- **THEN** `spring.liquibase.enabled` is `true`, using change log `classpath:/db/changelog/changelog.xml`

### Requirement: Dedicated schema-migration entrypoint

The system SHALL support running only `DataSourceAutoConfiguration` and `LiquibaseAutoConfiguration` (skipping the full application context) when invoked with a single `init`
argument, for use as a pre-deploy migration step.

#### Scenario: Init argument supplied

- **WHEN** the application is started with exactly one argument equal to `init`
- **THEN** it boots a minimal Spring context restricted to datasource and Liquibase auto-configuration under the `init` profile, and does not start the web server or other
  application beans

### Requirement: Shared base entity with created/deleted audit fields

The system SHALL provide abstract base entities (`AbstractCreateEntity`, `AbstractModifyEntity`) that every persistent entity extends, carrying an identity, creation metadata,
soft-delete state, and optimistic-locking version, so domain entities do not reimplement this per module. The identifier SHALL come from `specmorrow_seq` before insertion so an
internal reference can be generated from it in the same insert. Entities SHALL set their own `createdAt`, because some derive it from related data (a change-request thread uses its decision's instant, a snapshot its `syncedAt`); the auditing infrastructure SHALL stamp only actors.

#### Scenario: New entity persisted

- **WHEN** an entity extending `AbstractCreateEntity` is persisted for the first time
- **THEN** its `id` is assigned from `specmorrow_seq` before insertion, its `createdAt` is the instant the entity set at construction (truncated to column precision where it is returned before reload), and `createdBy` is populated by the auditing infrastructure

#### Scenario: Entity extending AbstractModifyEntity is created

- **WHEN** an entity extending `AbstractModifyEntity` is persisted for the first time
- **THEN** its `deletedAt` is initialized to a far-future sentinel timestamp (`9999-12-31T00:00:00Z`), marking it as not deleted, `modifiedAt` is set to the current instant, and `modifiedBy` is populated by the auditing infrastructure

#### Scenario: Entity is soft-deleted

- **WHEN** code calls `delete(Instant)` or `delete(Instant, DeletedReason)` on an `AbstractModifyEntity`, and the entity is subsequently updated
- **THEN** `deletedAt` is set to the given timestamp, `deletedReason` is recorded, and `deletedBy` is copied from the current `modifiedBy`

#### Scenario: Checking deletion state

- **WHEN** `isDeleted()` is called on an `AbstractModifyEntity`
- **THEN** it returns `true` only if `deletedAt` is set and is not the far-future sentinel value

#### Scenario: Entity updated

- **WHEN** an entity extending `AbstractModifyEntity` is updated
- **THEN** the base entity refreshes `modifiedAt`, the auditing infrastructure refreshes `modifiedBy`, and the `sequence` version column is used for optimistic locking

### Requirement: UUID columns stored as strings

The system SHALL convert `UUID`-typed entity attributes to `String` for storage, applied automatically to every such attribute.

#### Scenario: Entity with a UUID field is persisted

- **WHEN** an entity attribute of type `UUID` is persisted
- **THEN** it is stored as its string representation, and read back as a `UUID` via the same converter, without requiring an explicit `@Convert` annotation on the field

### Requirement: Revision entity records who made a change

The system SHALL record, for every Envers-audited revision, the username of the principal that made the change, or the system identity `specmorrow` if no authentication is
present — the same identity the auditor provider stamps on `created_by`/`modified_by`, so a revision and the entity's own audit columns never disagree about who acted.

#### Scenario: Authenticated change creates a revision

- **WHEN** an Envers-audited entity is changed during an authenticated request
- **THEN** a new `Revision` row is created with `by` set to the authenticated principal's name

#### Scenario: Unauthenticated or system change creates a revision

- **WHEN** an Envers-audited entity is changed with no authentication present in the security context
- **THEN** the new `Revision` row has `by` set to `specmorrow`

### Requirement: Conditional uniqueness is enforced with active slot keys

Domain invariants that allow at most one active record for a logical key SHALL be enforced under concurrent writes by a relational unique constraint over an application-maintained,
non-null slot key. The slot key SHALL be populated while the record participates in the invariant and cleared when it becomes terminal. This is the service-wide `active_marker`
pattern.

The unique constraint SHALL target the slot key itself rather than a composite containing nullable columns. This avoids relying on database-specific `NULL` behavior in unique
indexes and does not depend on a database-generated column. Each domain specification remains responsible for defining the logical key, the participating states, and the
caller-visible conflict outcome.

#### Scenario: Concurrent writes contend for one logical slot

- **WHEN** two concurrent transactions attempt to create active records for the same logical key
- **THEN** the derived slot keys collide and the relational unique constraint admits at most one

#### Scenario: A terminal record releases its slot

- **WHEN** a record stops participating in its domain uniqueness invariant
- **THEN** its active slot key is cleared so a later record may claim the same logical slot

### Requirement: State-changing operations share durable idempotency claims

Idempotent state-changing operations SHALL use the service's shared idempotency-claim table. A claim maps a caller-supplied key to its durable outcome, is written in the same
transaction as the state change, and is protected by a unique constraint. A claim MAY additionally carry a content fingerprint of the request it was first claimed under, computed
by the `ContentFingerprint` mechanism this specification defines for duplicate-detection fingerprints below; `service-idempotency` defines how that fingerprint governs replay
versus refusal on a later key match.

The claim SHALL be reserved before the domain object or any external resource is created. When two requests race for the same key, only the reservation winner proceeds; the loser
receives a retryable
`409 Conflict`, and a later retry replays the winner's outcome. Claim retention SHALL be configurable and at least as long as the greatest duplicate-detection window of any
operation using the shared table. A periodic sweep MAY remove expired claims.

For a multi-item operation, replayable per-item outcomes SHALL be associated with both the claim and the affected entity, and a successful outcome SHALL commit in the same
transaction as its state change. Each domain specification remains responsible for defining replay authorization, the replayed response, outcome granularity, cleanup of external
resources, and behaviour without a key.

#### Scenario: Concurrent requests reserve one claim

- **WHEN** two state-changing requests concurrently use the same idempotency key
- **THEN** the unique claim reservation admits one request and the other receives a retryable `409 Conflict`

#### Scenario: State and outcome commit atomically

- **WHEN** an idempotent state change succeeds
- **THEN** its domain state and replayable outcome are committed in the same transaction

#### Scenario: Shared retention covers domain duplicate windows

- **WHEN** claim retention is configured
- **THEN** it is no shorter than the longest duplicate-detection window among operations using the shared table

### Requirement: Duplicate-detection fingerprints use canonical unambiguous input

A persisted fingerprint used for duplicate detection SHALL be computed over the domain-defined fields after their domain-defined canonicalization. The contributing values SHALL use
an unambiguous length-delimited encoding in which field boundaries are explicit and `null` differs from an empty value.

A fingerprint containing low-entropy PII or identifiers SHALL use HMAC-SHA256 with a secret pepper, not an unkeyed digest. The pepper SHALL remain stable within an environment. A
blank pepper SHALL fail startup, and a committed development default SHALL be rejected outside local/test profiles. A fingerprint whose inputs are not sensitive MAY use SHA-256
without a key. Domain specifications remain responsible for selecting the fields, their canonicalization, duplicate windows, exemptions, and caller-visible conflict behaviour.

#### Scenario: Field boundaries cannot collide

- **WHEN** two input tuples differ only in which field contains delimiter-like text
- **THEN** their encoded fingerprint inputs and resulting fingerprints differ

#### Scenario: Sensitive fingerprint has no production pepper

- **WHEN** a non-local environment starts with a blank or committed development pepper
- **THEN** startup fails before a sensitive fingerprint can be computed

### Requirement: Domain audit history uses the service revision store

An entity whose domain specification requires reconstructable history SHALL use Hibernate Envers and the service revision entity. Its audit table SHALL follow the
`<entity_table>_audit` naming convention. The domain specification defines which information is revisioned, which information is excluded, and how history is exposed; this
specification defines the common persistence mechanism.

A history read SHALL return, for every revision it exposes, the revision number, the revision timestamp, the revision type (`ADD`, `MODIFY` or `DELETE`), the username recorded on
that revision, and the state of the entity at that revision expressed in the same representation the capability's single-resource read uses.

The state at a revision SHALL be taken from the audited revision record. A field excluded from auditing because it is immutable SHALL be carried over from the current record, since
its current value is also its value at every revision. A field excluded from auditing while remaining mutable SHALL be absent from the returned state rather than carrying a current
value that was not that field's value at that revision.

#### Scenario: An audited entity changes

- **WHEN** a field selected for domain audit changes
- **THEN** Envers records the change in that entity's audit table and associates it with the service revision

#### Scenario: History entry carries the entity state and its author

- **WHEN** a caller reads the history of an entity that has been modified
- **THEN** each returned revision carries its revision number, timestamp, type, the username that made the change, and the entity's state at that revision

#### Scenario: Immutable non-audited fields are carried from the current record

- **WHEN** a returned revision belongs to an entity that excludes immutable fields from auditing
- **THEN** those fields carry the current record's values in the returned state, rather than being absent or null

#### Scenario: Mutable non-audited fields are absent

- **WHEN** a returned revision belongs to an entity that excludes a mutable field from auditing
- **THEN** that field is absent from the returned state

### Requirement: A stale write is refused, not applied

A write to an entity extending `AbstractModifyEntity` SHALL be refused as a conflict when the `sequence`
optimistic-lock value it was read under is no longer the entity's current value, and SHALL apply nothing. A read-modify-write path SHALL surface this as a retryable conflict rather
than silently overwriting a concurrent change.

#### Scenario: The entity moved on

- **WHEN** a write is composed against a `sequence` value that is no longer the entity's current value
- **THEN** the write SHALL be refused as a conflict and the entity SHALL be unchanged

### Requirement: An audited change is made through the loaded entity

A change to an entity with revision history SHALL be made by mutating the instance already loaded and persisting it through the entity manager, not by a bulk update statement that
writes rows directly. A bulk write bypasses Envers and leaves no revision — the wrong trade for anything a person may later need to reconstruct.

#### Scenario: A change to an audited value

- **WHEN** an audited entity's value is changed
- **THEN** the change SHALL be made through the loaded entity so a revision is recorded, rather than by a direct bulk write

### Requirement: Monetary values are stored as decimals with their currency

A monetary value SHALL be persisted as an exact decimal amount together with its currency, and SHALL never pass through binary floating point — in storage, in comparison, or in a
lookup key.

#### Scenario: Amounts are compared or keyed

- **WHEN** amounts are deduplicated, compared, or used as a lookup key
- **THEN** the comparison SHALL be decimal, never a round-trip through a binary floating-point type

### Requirement: Shared persistence schema is available before application startup

Liquibase SHALL create the `revision` and `idempotency_key` tables and the PostgreSQL `specmorrow_seq` sequence used by the shared persistence entities. The idempotency table SHALL
enforce uniqueness of `(idempotency_key, operation)`. The sequence increment SHALL match the base entity's allocation size of 50.

#### Scenario: Fresh PostgreSQL database

- **WHEN** the init migration runs against a fresh PostgreSQL database
- **THEN** both tables and the sequence exist, and Hibernate schema validation accepts their mappings

#### Scenario: Competing idempotency claims

- **WHEN** two rows have the same idempotency key and operation
- **THEN** the database refuses the second row through a unique constraint

### Requirement: Project records use soft deletion and revision history

Project and project membership records SHALL retain soft-deletion metadata and Envers revision history. Normal reads SHALL include only records whose deletion timestamp is later than the current time. A removed membership SHALL release its active membership uniqueness slot.

#### Scenario: Remove a member

- **WHEN** a project manager removes a member
- **THEN** the membership row is marked deleted, an Envers revision is recorded, and active membership queries omit it

#### Scenario: Re-add a removed member

- **WHEN** a user with a deleted membership is added again
- **THEN** a new active membership can be persisted while the old membership remains retained
