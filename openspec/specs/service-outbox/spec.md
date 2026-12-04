---
sidebar_label: Service Outbox
---

# Service Outbox Specification

## Purpose

Recovery of incomplete Spring Modulith event publications from the shared database registry.

## Requirements

### Requirement: Incomplete event publications are resubmitted

The system SHALL keep incomplete Spring Modulith event publications in its shared database-backed registry and retry eligible publications while the application remains running. The scheduled job SHALL use the service's scheduling toggle and distributed lock.

#### Scenario: Outbox resubmission is registered

- **WHEN** the application starts and scheduling is enabled
- **THEN** the outbox resubmission job is registered and can retry incomplete publications

#### Scenario: Scheduling is disabled

- **WHEN** the application starts with `scheduling.enabled=false`
- **THEN** the resubmission service remains registered while its scheduled trigger does not fire

