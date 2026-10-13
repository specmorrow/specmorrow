---
sidebar_label: Service Scheduling
---

# Service Scheduling Specification

## Purpose

Distributed job scheduling with ShedLock, preventing duplicate execution across instances.

## Requirements

### Requirement: Distributed lock for scheduled tasks

The system SHALL ensure a `@Scheduled` task annotated with ShedLock's scheduler-lock only executes on one node at a time in a multi-instance deployment, using a JDBC-backed lock
provider against the application's datasource.

#### Scenario: Multiple instances, same scheduled trigger

- **WHEN** a scheduled task fires at the same time on more than one running instance of the service
- **THEN** only one instance acquires the lock and executes the task; the others skip execution for that trigger

### Requirement: Default maximum lock duration

The system SHALL apply a default maximum lock hold time of 10 minutes to scheduled tasks that do not specify their own `lockAtMostFor`.

#### Scenario: Scheduled task without explicit lock duration

- **WHEN** a `@SchedulerLock`-annotated method does not specify `lockAtMostFor`
- **THEN** the lock is automatically released after 10 minutes even if the task has not completed, preventing a crashed node from holding the lock indefinitely

### Requirement: Scheduling can be toggled

The system SHALL expose a `scheduling.enabled` property (default `true`) governing whether
`@Scheduled` triggers fire. The distributed lock and its provider SHALL remain active regardless of the toggle, so lock behaviour stays exercisable even while triggers are
disabled.

#### Scenario: Scheduling enabled

- **WHEN** `scheduling.enabled` is `true` (or unset)
- **THEN** every `@Scheduled` job fires on its configured trigger

#### Scenario: Scheduling disabled

- **WHEN** `scheduling.enabled` is `false`
- **THEN** no `@Scheduled` job fires, and the lock provider bean remains registered
