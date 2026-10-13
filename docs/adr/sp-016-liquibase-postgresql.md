# ADR sp-016: Liquibase conventions

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-13

Technical Story: Harmonizing the way we use Liquibase in our projects

## Context and Problem Statement

Most projects use Liquibase to handle schema evolution. The library allows us to create tables and add/remove columns, so that the application code works correctly.

Since we have many projects, developers have taken a slightly different approach on how to use Liquibase:

- run Liquibase when the main container starts, or use an init-container
- use one single XML file, have a separate XML file for each change, or store them per domain / entity
- use pre-conditions or not
- naming convention for the changeset-ids and authors
- use XML or YAML
- use contexts for running a changeset in a specific environment
- use `DATABASECHANGELOGLOCK` tables, or use session locks
- single change per changeset for DDL changes

## Decision Drivers

* Run migrations safely before application readiness is exposed.
* Keep schema history organized and reviewable.
* Make changesets portable, predictable, and recoverable.

## Considered Options

* Init-container migrations with version-organized XML changelogs.
* Run Liquibase during application startup.
* Use handwritten SQL or another migration tool as the primary path.

## Decision Outcome

Chosen option: "init-container migrations with version-organized XML changelogs", because it prevents readiness failures during long-running migrations and establishes one
consistent migration shape.

### Startup

Liquibase should run as an init-container. The reason for this is that a schema migration might take several minutes, depending on the size of the database. During the migration,
the application readiness endpoint will not work, which might trigger Kubernetes to restart the pod. If this happens, the Liquibase lock might still be present, causing the
subsequent startup to crashloop.

Configure the init-container and application profiles so the migration runs before the application becomes ready.

### File organization

Changesets should be organized in a separate file per major version. For instance, if the application version is on 1.2.3, then there will be three separate files: `v1.0.xml`,
`v1.1.xml`, and `v1.2.xml`.

### Pre-conditions

Since Liquibase is a tool that knows exactly which changesets have been executed, there is no need for pre-conditions by default. However, if a developer suspects that the database
state might be out of sync, it is recommended to use pre-conditions to check for the existence of a table or column.

### Naming conventions for ID and AUTHOR

For changesets, use the following naming convention:

`YYYYMMDDhhmm-SEQ`

For instance, `202309281649-01`. This allows us to track the date and time when a changeset was introduced and reduces the risk of duplicate IDs. The sequence number allows us to
split a migration into multiple changesets with incrementing sequences.

For authors, use the developer's username, excluding the organization domain. For example: `d.urban`.

### File format XML or YAML

Liquibase supports a variety of file formats; use XML. The XML format allows developers to use an XML schema so the IDE can validate the file and provide auto-completion.

Changeset files should be stored in `src/main/resources/db/changelog`. To support refactoring in the future, use the following attributes in the master changelog file:

```xml
<?xml version="1.0" encoding="UTF-8"?>

<databaseChangeLog
    xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
    xmlns="http://www.liquibase.org/xml/ns/dbchangelog"
    xsi:schemaLocation="http://www.liquibase.org/xml/ns/dbchangelog http://www.liquibase.org/xml/ns/dbchangelog/dbchangelog-3.0.xsd"
    logicalFilePath="changelog.xml">

    <include file="v1.0.xml" relativeToChangelogFile="true"/>
    <include file="v1.1.xml" relativeToChangelogFile="true"/>
    <include file="v1.2.xml" relativeToChangelogFile="true"/>
</databaseChangeLog>
```

Without `logicalFilePath`, Liquibase includes the `db/changelog` folder in the `DATABASECHANGELOG` table. The same principle applies to the `relativeToChangelogFile` directive.

### Contexts

Liquibase supports running a changeset only when a specific context is active. Although usage is highly discouraged because all environments should be identical, contexts can be
useful to recover from illegal data in one environment.

For example, the following Spring property disables migrations by default:

```yaml
spring:
    liquibase:
        contexts: none
```

The active contexts can be overridden for a specific environment:

```yaml
spring:
    liquibase:
        contexts: ae,test,ae-test
```

This allows a changeset to run only in a named environment:

```xml

<changeSet author="d.urban" id="202309061310-01" context="ae">
    <insert tableName="role">
        <column name="id" valueNumeric="426"/>
        <column name="name" value="PLATFORM_INTEGRATION_MESSAGING"/>
    </insert>
</changeSet>
```

### Session locks

Liquibase uses a locking service to ensure that two containers are not trying to migrate the schema at the same time. The default implementation uses a table called
`DATABASECHANGELOGLOCK`, which has one row. A lock flag is updated when Liquibase starts and is released when all changes are applied. However, the lock is not automatically
released if the container is stopped unexpectedly, which can result in a crashloop that requires manual database intervention.

Until this issue is fixed by Liquibase, use the session-lock extension when the deployment requires crash-safe database locks:

```groovy
implementation "com.github.blagerweij:liquibase-sessionlock:1.6.5"
```

This extension uses a database-specific lock to acquire the mutex, which is automatically released if the application crashes.

### Single change per changeset for DDL

By default, Liquibase executes changes in a database transaction and rolls the transaction back if a change cannot be applied. Some databases do not support rollbacks for DDL
statements. If a changeset contains multiple changes and the first succeeds while the second fails, Liquibase may assume the entire changeset was rolled back even though the first
change remains applied.

One possible workaround is to add pre-conditions to every change, but the preferred convention is simpler:

**Use one DDL change per changeset.**
