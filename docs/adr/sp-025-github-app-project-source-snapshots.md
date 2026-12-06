# ADR sp-025: GitHub App connections and immutable project source snapshots

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-15

## Context and Problem Statement

Projects need read-only access to repository OpenSpec content, while a deployment can have several GitHub Apps installed across different repositories. The service must avoid tying repository access to a user token, keep long-lived credentials out of project data, and preserve the precise source used by later review work.

## Decision Drivers

* Scope repository access to one chosen GitHub App installation and repository per project.
* Keep app private keys and installation access tokens out of the database, API responses, and logs.
* Make imported content reproducible even after the default branch advances or the repository is disconnected.
* Preserve the last successful snapshot if an import is incomplete or fails.
* Follow the existing modular monolith, service, persistence, and idempotency conventions.

## Decision Outcome

1. Deployment configuration SHALL provide one or more GitHub App IDs and their private keys. Private keys remain in deployment-managed secret configuration; adopting a separate Vault service is not required by this architecture. The UI SHALL list configured App IDs and SHALL NOT request IDs as free text.
2. The backend SHALL resolve the installation ID from the selected App and repository using an App JWT. A project binding SHALL persist the selected App ID, resolved installation ID, immutable GitHub repository ID, repository owner/name, default branch, and sync status. Installation tokens are short-lived and SHALL be held only for the outbound request flow.
3. GitHub access SHALL be read-only and use the GitHub App installation token. GitHub API calls SHALL use Feign with the client-specific transient retry and concurrency policy required by `service-api-integration`.
4. A sync SHALL resolve one commit SHA, read that commit's Git tree and blobs, validate the complete import, then persist the snapshot. It SHALL store each recognized file's normalized OpenSpec path, exact UTF-8 content, content hash, and archived state. A project/repository/commit combination identifies one immutable snapshot.
5. Snapshot rows and file rows SHALL be committed atomically. A failed or invalid sync SHALL update connection status while retaining the last successful snapshot. Disconnect SHALL soft-delete only the active binding and retain all snapshots.
6. Remote synchronization SHALL fetch and validate before claiming an idempotency key. After remote success, the idempotency claim, snapshot, files, current connection state, and replay outcome SHALL commit together. Retries of a saved key first check project access, then replay the scoped outcome or reject changed content.
7. Every API read of connection state or snapshot data SHALL enforce project membership. JPA entities SHALL stay inside the backend.

## Consequences

* A project can move between installations or repositories without relying on an individual user's credential lifecycle.
* Deployment operators must configure the App list and grant each App only the required repository contents read permission.
* Database storage grows with each distinct source commit because snapshots retain file contents. Snapshot retention and content deduplication remain future operational decisions.
* A failed first import may leave a visible connection record with error status and no snapshot; a failed replacement keeps the previous active binding.
* Reusable GitHub client configuration, credential rotation, and GitHub Enterprise URL support can be decided separately if needed.

## Links

* Refined by [sp-035](sp-035-approve-specs-before-implementation.md) (token scope)
* Amended by [sp-029: Acquire snapshot source and history through a private bare Git cache](sp-029-git-backed-source-acquisition.md)
* Amended by [sp-034: The GitHub App approves pull requests whose changes are fully approved](sp-034-github-app-approves-fully-approved-prs.md) (rule 3)
* [Project connection capability](../../openspec/specs/project/spec.md)
* [OpenSpec snapshot capability](../../openspec/specs/openspec/spec.md)
* [sp-013: Idempotency claim and content verification](sp-013-idempotency-key-content-verification.md)
* [sp-014: Modular monolith](sp-014-modular-monolith.md)
* [sp-016: Liquibase and PostgreSQL](sp-016-liquibase-postgresql.md)
* [sp-017: Keycloak resource server](sp-017-keycloak-resource-server.md)
* [sp-018: Spring application conventions](sp-018-spring-application-conventions.md)
* [sp-019: API access and identifiers](sp-019-api-access-and-identifiers.md)
* [sp-020: Soft deletion and entity history](sp-020-soft-deletion-and-entity-history.md)
* Amended by [sp-041](sp-041-mcp-tool-contract.md) (rule 3: change pull request creation)
