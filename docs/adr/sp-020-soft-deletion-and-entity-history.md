# ADR sp-020: Soft deletion and entity history

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-14

Technical Story: Retain deleted domain records and make entity changes auditable using the persistence stack already present in Specmorrow.

## Context and Problem Statement

Hard deletion loses the data needed to explain prior decisions and debug incorrect records. The selected approach is soft deletion with Hibernate Envers for entity history. Specmorrow already has auditing infrastructure, Envers repository support, PostgreSQL, Liquibase, and common entity base classes, so these decisions must fit those local choices while preserving the existing database and dependency choices.

## Decision Drivers

* Preserve historical entity state and actor information.
* Exclude deleted records from normal application reads.
* Keep persistence conventions compatible with PostgreSQL and Specmorrow's entity base classes.

## Decision Outcome

* Domain entities SHALL retain deletion state using `deleted_at`, `deleted_by`, and optional `deleted_reason` fields. `deleted_at` SHALL default to `9999-12-31T00:00:00Z`, be indexed, and be set to the deletion time when a record is deleted.
* Supported deletion reasons are `RIGHT_OF_ERASURE`, `ARCHIVED`, `TEST_DATA`, and `OTHER`.
* Normal application reads SHALL filter for active records (`deleted_at > now`). A deletion SHALL NOT automatically delete linked records; linked-data deletion must be coordinated explicitly.
* Domain entities whose history is part of the product or operational audit trail SHALL use Hibernate Envers with `@Audited`; excluded fields SHALL use `@NotAudited`. Audit table names and Liquibase schema changes SHALL be explicit and versioned.
* Implementations SHALL extend or compose Specmorrow's existing entity base classes rather than adding organization-specific audit dependencies or copying another service's `AuditableEntity` implementation.
* Database schema changes SHALL use PostgreSQL-compatible Liquibase changesets and follow sp-016.

A physical purge, where legally or operationally required, is a separately specified retention operation; ordinary resource removal is a soft delete.

## Consequences

* Project membership removal must preserve the membership row and filter it from active member queries; this requires a follow-up OpenSpec change and Liquibase migration.
* Project entities and other auditable domain entities need explicit Envers mappings and audit-table migrations.
* Deleted records remain in the database; retention and right-of-erasure handling need explicit policies and tested purge procedures where applicable.

## Links

* [sp-016: Liquibase conventions](sp-016-liquibase-postgresql.md)
* [service persistence specification](../../openspec/specs/service-persistence/spec.md)
