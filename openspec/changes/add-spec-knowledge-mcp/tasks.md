# Tasks

## 1. Decisions and dependency

- [x] 1.1 Pin an MCP server library compatible with Spring Boot 4.2.0: Spring AI MCP server WebMVC at an exact version, else the MCP Java SDK (design D5). Verify `./gradlew build` succeeds and a smoke test starts the app with `/mcp` responding.
- [x] 1.2 Write `docs/adr/sp-041-mcp-tool-contract.md` (sp-030 is taken). It records that MCP tool schemas are a contract outside OpenAPI (an exception to sp-015), that each tool needs an endpoint-level itest, that sp-017/sp-019/sp-027 access rules apply, and the one write: a change PR created by the GitHub App with `Contents: write` and `Pull requests: write`. Mark sp-025 rule 3 and sp-034 rules 1 and 5 as amended, and link it from sp-015, sp-025 and sp-034. Verify the ADR follows `docs/adr/template.md`.
- [x] 1.3 Register `spec-knowledge=SP-K` in `openspec/spec-prefixes.conf` and the sp-009 table. Verify `scripts/check-spec-conventions.sh openspec/changes/add-spec-knowledge-mcp/specs/spec-knowledge/spec.md` passes.

## 2. Token audience

- [x] 2.1 Add an `oidc-audience-mapper` (`specmorrow-api`, access token) to `specmorrow-web` in `infra/dev/keycloak/realm-specmorrow.json`, and add the `specmorrow-mcp` public client (PKCE, loopback redirect URIs, same mapper). Verify that a fresh local login yields an access token whose `aud` contains `specmorrow-api`.
- [x] 2.2 Add the `aud` validator to the JWT decoder with `specmorrow.security.audience`, read from `KEYCLOAK_AUDIENCE` (required in prod, default `specmorrow-api` in dev), and update the itest token fixtures to carry the audience (design D5a). Verify with an itest that a token for another audience gets 401 on `/api/**`, and that the existing itests pass with audience-bearing tokens.
- [x] 2.3 Document the `KEYCLOAK_AUDIENCE` setting and the mapper-before-deploy ordering in the deployment docs and the `.env` example. Verify that the documented steps match Migration Plan step 3.

## 3. Parsing

- [x] 3.1 Extract the fence-aware line scanning from `RequirementAnchors` into the `openspec` module and make `RequirementAnchors` use it. Verify the existing review unit tests and itests still pass unchanged.
- [x] 3.2 Implement `SpecRequirementParser` for main specs (design D3): ID, title, body, scenarios, ordinal, purpose and sidebar label. Verify with unit tests covering an ID and no ID, fenced headings ignored, and a missing Purpose. Add a jqwik property test proving that fenced content never yields requirements (SP-K-0001).
- [x] 3.3 Implement reference extraction: ID mentions resolve to defined IDs, with no self-mentions and no unknown IDs. Verify with unit tests for SP-K-0002 scenarios.
- [x] 3.4 Move delta parsing (ADDED/MODIFIED/REMOVED/RENAMED into operations) so the conflict checks can use it from `openspec`. Verify with unit tests for each operation, including RENAMED FROM/TO.

## 4. Index persistence

- [x] 4.1 Add the Liquibase changeset `v1.15.xml` for `spec_capability`, `spec_requirement` (with the GIN tsvector index) and `spec_requirement_ref`, plus the completeness marker. Verify with `./gradlew integrationTest` migration startup.
- [x] 4.2 Add the entities and repositories, and `BaselineIndexService`, called within `OpenSpecSnapshotPersistenceService`'s transaction (design D2). Verify with an itest that saving a snapshot makes its index queryable, and that a forced parser failure leaves the previous baseline served (SP-K-0001 scenarios).
- [x] 4.3 Add the idempotent backfill of each project's latest snapshot. Verify with an itest that a pre-existing snapshot is indexed once on startup and skipped on a second run.

## 5. Knowledge services

- [x] 5.1 Add `ResponseBudget` with partial and continuation results (design D6). Verify with unit tests at, below and over the limit (SP-K-0011).
- [x] 5.2 Implement the project list, catalogue, search, get-requirements, read-spec and related read services, with the access gate and external-reviewer redaction (design D4, D8). Verify with service tests for SP-K-0003 through SP-K-0008 and SP-K-0018, including the depth-3 rejection and an exact-ID result ranked first.
- [x] 5.3 Implement the open-changes service from saved PR revisions, including the requirement filter and "not yet analysable" PRs. Verify with service tests for SP-K-0009.
- [x] 5.4 Implement the conflict-check service with all six finding kinds and deterministic ordering (design D7). Verify with service tests for every SP-K-0010 scenario, plus a jqwik property that the same input gives identical findings.

## 6. MCP endpoint

- [x] 6.1 Add the MCP tool adapters in `openspec.mcp`, with strict input schemas and descriptions stating "spec text only, no restricted data". Gate them on the `specmorrow.mcp.enabled` property. Verify that tool listing returns the eight read tools and `propose_change` (SP-K-0012).
- [x] 6.2 Protect `/mcp` and make `/.well-known/oauth-protected-resource` public in `SecurityConfiguration`. Add the metadata endpoint and the `WWW-Authenticate: Bearer resource_metadata=...` challenge (design D5, `service-keycloak` delta). Verify with itests that an unauthenticated `/mcp` call gets 401 with the metadata pointer, that the metadata is public and names the configured issuer, and that a wrong-audience token gets 401 on `/mcp`.
- [x] 6.3 Add endpoint-level itests under `src/itest`, one class per tool, through an MCP client against the running app. Cover member access, non-disclosing non-member, external-reviewer redaction, and partial responses. Verify with `./gradlew integrationTest`.
- [x] 6.4 Document MCP client setup (claude.ai connector, Claude Code, Codex) against the `specmorrow-mcp` client from 2.1 in `docs/mcp.md`. Verify by connecting Claude Code locally and running `catalogue` and `check_conflicts` against a local project.

## 6b. Change proposal

- [x] 6.5 Record the App self-approval decision in sp-041 (design D9, SP-K-0019): the App does not approve PRs it opened, and a person approves such PRs on GitHub (no sp-035 dependency). Skip the sp-034 approval when a `change_proposal` row exists for the PR, before the `pull_request_approval` claim. Verify with an itest that a fully approved proposal PR submits no review and reports outcome `NONE`, and that a person-opened PR still gets its approval (SP-K-0019).
- [x] 6.6 Add the `change_proposal` table (Liquibase, project, name, content hash, PR number, requester; unique per project, name and hash) and the `PROPOSE_CHANGE` purpose to `GitHubInstallationTokenService`. Verify with a unit test that the token request carries the two write permissions for the binding's repository only and that other purposes are unchanged, and with an itest that a proposal asks for the `PROPOSE_CHANGE` purpose.
- [x] 6.7 Implement `ChangeProposalService` (design D9): name and path validation, size limit, the conflict check with blocking and advisory kinds, claim before GitHub call, branch, commit and PR creation, branch cleanup on failure. Verify with service tests for every SP-K-0013 and SP-K-0016 scenario, and a jqwik property that no accepted path ever falls outside `openspec/changes/<name>/` (SP-K-0013).
- [x] 6.8 Enforce the SP-K-0014 membership and role rule, including refusing a non-member administrator and add the `propose_change` tool and the `propose-change` prompt to `openspec.mcp`, gated by `specmorrow.mcp.propose.enabled`. Verify that tool listing also returns `propose_change` and that the prompt text asks for confirmation before the tool call (SP-K-0015). The membership rule uses `ProjectAccessService.requireAccess` plus `isMember`, because the existing `requireMember` error text speaks of recording decisions.
- [x] 6.9 Add endpoint-level itests under `src/itest` for `propose_change` and the prompt, with a stubbed GitHub API: clear draft, blocking finding, advisory finding, bad path, name in use, repeat, external reviewer, non-member, missing App permission. Verify with `./gradlew integrationTest`, and that a proposed PR is listed by `open_changes` after the next discovery.
- [ ] 6.10 Extend `docs/mcp.md` with the proposal flow and the GitHub App permission step, and add the permission acceptance to the deployment docs. Verify by running the full conversation locally in Claude Code against a test repository and confirming the PR shows up in Specmorrow.

## 7. Integration verification

- [x] 7.1 Index a copy of the target requirements repository's baseline in a local project. Verify that the count is about 1,500 ID'd requirements, that `related` on `SE-AC-0004` at depth 2 stays within budget, and that the largest capability reads in parts. Record timings in `verification.md`.
- [x] 7.2 Run `openspec validate add-spec-knowledge-mcp --strict`, `./gradlew check` and `./gradlew integrationTest`. Verify that all pass and record the results in `verification.md`.

## Workflow follow-up

- Archive the change after review, syncing `spec-knowledge` into `openspec/specs/` and adding `sidebar_label: Spec knowledge` frontmatter to the new main spec (left out of the delta because strict validation rejects text above the first section).
- Phase 2 (separate change): embeddings and hybrid search behind `search_requirements`.
