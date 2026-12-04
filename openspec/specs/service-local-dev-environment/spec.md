---
sidebar_label: Service Local Dev Environment
---

# Service Local Dev Environment Specification

## Purpose

Docker Compose stack (PostgreSQL) and profile wiring used for local development and integration testing.

## Requirements

### Requirement: Local dependency stack via Docker Compose

The system SHALL provide an `infra/dev/compose.yaml` that brings up PostgreSQL as a local dependency for development and integration testing, with a health check gating readiness.

#### Scenario: Starting the local stack

- **WHEN** a developer runs `docker compose -f infra/dev/compose.yaml up`
- **THEN** the PostgreSQL container starts and reports healthy via its configured health check before dependent services are considered ready

### Requirement: Fixed local port mapping

The system SHALL expose PostgreSQL on host port 5432 so that `application-dev.yml` can reference it without additional discovery.

#### Scenario: Application connects using dev profile

- **WHEN** the application starts with the `dev` profile against the local Compose stack
- **THEN** it connects to PostgreSQL at `127.0.0.1:5432`
