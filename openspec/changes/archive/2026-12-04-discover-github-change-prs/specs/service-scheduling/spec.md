---
sidebar_label: Service Scheduling
---

## ADDED Requirements

### Requirement: GitHub change PR discovery runs every fifteen minutes

When `scheduling.enabled` is true or unset, the system SHALL trigger PR discovery at UTC minutes 00, 15, 30 and 45 using the existing JDBC-backed ShedLock provider and database time. One node SHALL dispatch each trigger with lock name `github-change-pr-discovery`, minimum duration one minute and maximum duration fourteen minutes. The dispatcher SHALL start no new project after twelve minutes and SHALL persist a stable iteration cursor to resume remaining connected projects on later ticks. Scheduled and manual discovery SHALL share a per-binding lock with a ten-minute maximum; each binding's complete execution including remote retries and publication SHALL be bounded to eight minutes and SHALL NOT publish after its deadline or binding invalidation. A busy binding SHALL be skipped by the scheduler. Disabled scheduling SHALL stop timer execution while preserving lock infrastructure and authorized manual synchronization. Scheduled writes SHALL use a named system audit actor; no user token SHALL be fabricated.

#### Scenario: Two nodes receive the same trigger
- **WHEN** two service instances receive the same quarter-hour trigger
- **THEN** only one dispatcher runs and the competing instance skips that trigger

#### Scenario: A project exceeds its execution budget
- **WHEN** remote calls or persistence cannot finish before the per-binding deadline
- **THEN** that attempt stops without late publication, retains previous successful data with an error, and another lock holder cannot overlap its publication

#### Scenario: A sweep exceeds its dispatch budget
- **WHEN** connected projects cannot all be attempted within twelve minutes
- **THEN** the job starts no further projects and a later tick resumes from the cursor without permanently starving later projects

#### Scenario: Scheduled and manual synchronization compete
- **WHEN** a manual discovery holds a binding lock at the next scheduled attempt
- **THEN** the job skips that binding without performing a second simultaneous import

#### Scenario: Scheduling is disabled
- **WHEN** scheduling.enabled is false
- **THEN** no timer-driven discovery runs and the JDBC provider and authorized manually triggered discovery remain usable

#### Scenario: A node crashes during import
- **WHEN** the lock-holding instance crashes before publishing a generation
- **THEN** no partial generation becomes current, its lease expires within the configured maximum, and a subsequent attempt can recover without duplicating immutable revisions
