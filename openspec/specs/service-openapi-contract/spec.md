---
sidebar_label: Service OpenAPI Contract
---

# Service OpenAPI Contract Specification

## Purpose

Defines the reviewable HTTP contract and repeatable server/client generation workflow.

## Requirements

### Requirement: The HTTP contract is committed in one OpenAPI source

The system SHALL keep the Specmorrow HTTP contract in `openapi/specmorrow.yaml`. The contract SHALL use `$ref` to split operations, schemas, and parameters across resource files. It SHALL express project creation as an `ADMIN` operation; project list and detail as member-scoped operations; and member listing, addition, and removal operations. The contract SHALL be the input for server and client generation.

#### Scenario: Project operations are reviewed

- **WHEN** a contributor changes a project or membership operation or schema
- **THEN** the change is visible in the committed OpenAPI contract before generated types are updated

### Requirement: Server and client types are generated from the same contract

The build SHALL generate Spring interfaces and DTOs and a TypeScript client from the committed contract without custom JavaSpring template overrides. Java compilation SHALL use the generated server types. Generated code SHALL NOT be committed.

#### Scenario: Generate both targets

- **WHEN** the OpenAPI generation tasks run
- **THEN** both targets are generated from `openapi/specmorrow.yaml` and the Java types compile with the application

#### Scenario: Generated code stays out of the repository

- **WHEN** server or client code is generated from the contract
- **THEN** it is written to a location ignored by Git and is regenerated on every build

### Requirement: Project URLs omit a path version

The project creation and read operations SHALL use `/api/projects` and `/api/projects/{ref}` respectively, without a version segment in the URL.

#### Scenario: Project paths are generated

- **WHEN** the OpenAPI contract generates server and client code
- **THEN** the generated project operations use `/api/projects` and `/api/projects/{ref}`

### Requirement: External identity subjects are excluded from URL paths

The HTTP contract SHALL NOT place an identity-provider subject in a URL path parameter. Operations targeting a subject SHALL accept it in a request body.

#### Scenario: Remove a project member

- **WHEN** a client removes a project member
- **THEN** it supplies the member subject in the request body and the URL contains only the project internal reference

