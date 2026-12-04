# ADR sp-021: Stage database field and table removal across deployments

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-14

Technical Story: Keep application rollback possible when retiring persisted fields or tables.

## Context and Problem Statement

Dropping a database field or table in the same deployment that removes its application usage can prevent rollback to the previous application version. A two-cycle removal process preserves rollback compatibility.

## Decision Drivers

* Preserve rollback compatibility during deployment.
* Ensure unused schema objects are eventually removed.

## Decision Outcome

Database fields and tables SHALL NOT be dropped in the same deployment cycle as the application code that stops using them. First deploy code that no longer reads or writes the object and create the tracked migration work. After at least one week of healthy operation, deploy the Liquibase changeset that drops the object. Follow sp-016 for migration format and sequencing.

## Consequences

* Schema cleanup takes at least two deployment cycles.
* Removal work must be tracked when application usage is removed so cleanup is not forgotten.

## Links

* [sp-016: Liquibase conventions](sp-016-liquibase-postgresql.md)
