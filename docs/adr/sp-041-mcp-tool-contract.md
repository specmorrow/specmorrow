# ADR sp-041: MCP tools are a tool contract outside OpenAPI, with one write: a change pull request

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-12-06

## Context and Problem Statement

People discuss changes from their own Claude or Codex client. Specmorrow serves spec knowledge to that client over the Model Context Protocol (MCP) at `/mcp`, and can turn an agreed draft into a change pull request. MCP tool schemas are not REST operations, so sp-015 (OpenAPI as the contract) does not describe them. sp-025 rule 3 keeps GitHub access read-only, and sp-034 rules 1 and 5 allow only a review submission. A pull request needs more.

## Decision Drivers

* Tool schemas need one reviewed contract and tests, like REST endpoints.
* The same access rules apply to every entry point (sp-017, sp-019, sp-027).
* No user GitHub credential in Specmorrow (sp-025).
* A person, not the App, decides whether a proposed change merges.

## Considered Options

* MCP tools as a documented contract with endpoint-level tests; the project's GitHub App opens the pull request.
* Generate an OpenAPI description of the tools.
* Each user links a GitHub account and the pull request is opened as that person.

## Decision Outcome

Chosen option: "MCP tools as a documented contract; the GitHub App opens the pull request", because it needs no new credential model and keeps one access path.

1. MCP tool and prompt schemas are a contract outside OpenAPI. This is an exception to sp-015. Each tool and prompt SHALL have an endpoint-level integration test under `src/itest`, run through an MCP client against the running app.
2. Every tool SHALL enforce the access rules of sp-017, sp-019 and sp-027, including external-reviewer redaction. `list_projects` is the only tool that takes no project reference. Tokens SHALL carry the configured Specmorrow audience.
3. `propose_change` is the only write. It SHALL use an installation token with `Contents: write` and `Pull requests: write` for the project's bound repository only, obtained through its own `GitHubInstallationTokenService.Purpose`. This amends sp-025 rule 3 and sp-034 rules 1 and 5: GitHub access stays read-only except for submitting a review (sp-034) and opening a change pull request.
4. Only an owner or active non-external-reviewer member of the project may propose. Specmorrow SHALL write only under `openspec/changes/<name>/` on a new branch and SHALL NOT merge, delete other branches or change repository settings.
5. The App SHALL NOT approve a pull request it opened through `propose_change`; a person with write access approves on GitHub. The sp-034 listener SHALL skip the approval when a `change_proposal` row exists for the pull request, before it claims a `pull_request_approval` row, so the outcome stays `NONE` and never shows as refused (SP-K-0019). Specmorrow adds no merge gate of its own.
6. A tool or prompt reads a thread of the review module by its short number only, and never carries thread text in a prompt. `get_change_request` SHALL apply rule 2, SHALL give the same not-found answer for an unknown number, a caller outside the project and a discussion, and SHALL NOT log thread content (SP-K-0020, SP-K-0023). `propose_change` MAY take a change request number: it SHALL resolve it before it claims or sends anything, include it in the proposal's content hash only when given, and record the pull request against the thread (SP-K-0022). The openspec module reaches threads through the `ChangeRequestSource` interface that the review module implements, because the review module already depends on it (sp-014). Specmorrow SHALL NOT change a thread's status because of the pull request.

### Negative Consequences

* Tool schemas can drift from clients' expectations without a generated contract; tests are the guard.
* Each GitHub App installation must accept the new permissions.

## Links

* Amends [sp-025](sp-025-github-app-project-source-snapshots.md) rule 3
* Amends [sp-034](sp-034-github-app-approves-fully-approved-prs.md) rules 1 and 5
* Exception to [sp-015](sp-015-openapi-source-of-truth.md)
* [sp-017](sp-017-keycloak-resource-server.md), [sp-019](sp-019-api-access-and-identifiers.md), [sp-027](sp-027-admin-role-grants-project-access.md)
* [Change proposal](../../openspec/changes/archive/2026-12-06-add-spec-knowledge-mcp/proposal.md)
* [Change requests as the start of a proposal](../../openspec/changes/link-change-requests-to-proposals/proposal.md)
