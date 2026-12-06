# Design

## Context

See proposal.md (Why) for the motivation and specs/spec-knowledge/spec.md for the requirements. Current state:

- **Baseline snapshots.** These are saved in `openspec_snapshot` and `openspec_snapshot_file` (path, content, content hash, archived flag) by `OpenSpecSnapshotPersistenceService`. A new snapshot is created only when content changes.
- **Open change PRs.** These are discovered and saved per binding by `PullRequestPersistenceService`. A saved PR revision's payload is a `ChangePullRequestDto` including the change `files`. The review module already reads it via `PullRequestQueryService.revision`.
- **Delta parsing.** `RequirementAnchors` in the `review` module parses delta sections (ADDED/MODIFIED/REMOVED/RENAMED) with fence-aware rules. Nothing parses main specs into requirements yet.
- **Access.**
  - `ProjectAccessService.requireAccess(ref, subject)` is the single project gate (sp-027) and gives non-disclosing errors (sp-019).
  - `ScenarioRedaction` handles the external-reviewer rule (sp-017).
- **Platform.** Spring Boot 4.2.0, a Spring Modulith monolith (sp-014), Postgres via Liquibase (sp-016), OpenAPI-first REST (sp-015).
- **Target corpus.** About 1,500 requirements carry IDs (`RI-EX-0001` style). 610 IDs are mentioned across files, and the largest neighbourhood at depth 2 is 132 requirements. The largest spec is 116 KB.

## Goals / Non-Goals

**Goals:**
- An index and checks that are deterministic and rebuildable, with no LLM and no embeddings.
- One service layer that the MCP tools call now and an in-app chat or REST endpoints could reuse later.
- Bounded responses, so an assistant's context stays predictable (about 25k tokens per tool call at most).
- A guided path from a business conversation to a reviewable change pull request, with one write tool and no LLM in Specmorrow.

**Non-Goals:**
- Embeddings or vector search. These come in phase 2, behind the same search tool.
- An LLM call from Specmorrow, an in-app chat UI, or storing conversations.
- Any write tool other than `propose_change`: no editing, updating or closing of existing pull requests, no merging, no commenting. Revising a proposal after review feedback happens in the pull request.
- Checking a target repository's own prefix registry. That configuration lives in that repository and is not generic.
- Querying older baselines. Tools answer from the latest indexed baseline only.
- Cleaning up index rows of superseded snapshots.

## Decisions

### D1. Index lives in the `openspec` module, keyed by snapshot

New tables:
- `spec_requirement`: id, snapshot_id, capability_path, requirement_key, requirement_id (nullable), title, body, scenarios, ordinal, content_hash, `search tsvector`
- `spec_requirement_ref`: snapshot_id, from_requirement, to_requirement
- `spec_capability`: snapshot_id, path, sidebar_label, purpose, requirement_count

Rows are insert-only per snapshot. A new snapshot gets new rows; nothing is updated or deleted, which fits sp-020 without soft-delete columns. "Latest indexed baseline" means the newest snapshot of the project that has a `spec_index_complete` marker.

- **Why `openspec`:** it owns snapshots. A new `knowledge` module would need an sp-014 amendment just to read snapshot data across a module boundary.
- **Alternative rejected:** content-addressed rows shared across snapshots, which store less but need membership joins and garbage collection. Revisit if storage becomes a concern (about 4 MB per changed baseline).

### D2. Index at snapshot save, same transaction

`OpenSpecSnapshotPersistenceService` calls a new `BaselineIndexService` after writing files and before commit. Parsing about 3.3 MB of markdown and batch-inserting about 1,700 rows takes well under a second.

The same transaction means a snapshot is never visible without its index, which satisfies the "failed indexing keeps the previous baseline" scenario. A parse failure rolls back the snapshot save and is reported as a sync failure. That matches the existing "failed retrieval leaves the last successful snapshot" requirement in `openspec`.

- **Alternative rejected:** an asynchronous indexer triggered by an event. It needs a separate completeness marker and retry handling, for no latency benefit at this size.
- **Backfill:** a one-off `ApplicationRunner` (or Liquibase custom change) indexes each project's latest existing snapshot.

### D3. Main-spec parser shares fence rules with `RequirementAnchors`

A new `openspec.service.SpecRequirementParser` parses `### Requirement:` blocks under `## Requirements` (and any `##` section) in main specs. It ignores fenced code with the same rules as `RequirementAnchors`. It also extracts:
- the requirement ID, from a leading code span matching `[A-Z][A-Z0-9]*(?:-[A-Z0-9]+)*-\d{3,}`
- the scenarios, each `#### Scenario` block
- the purpose, the first paragraph of `## Purpose`
- the sidebar label, from frontmatter

The fence-handling helper is extracted into `openspec` and `RequirementAnchors` reuses it. Review already depends on openspec, so this keeps one fence implementation.

Requirement key is the ID when present, else `capability_path + normalised title`. Normalised means whitespace collapsed and case folded, which is how OpenSpec matches MODIFIED headers.

### D4. Search is Postgres full-text plus an exact-ID boost

- A `search` tsvector holds the title (weight A) and the body (weight B). It is built in the insert using the `english` configuration and backed by a GIN index.
- Queries use `websearch_to_tsquery` ranked by `ts_rank_cd`.
- If the query text matches an indexed `requirement_id` exactly, that row is put first.
- The capability prefix filter is `capability_path LIKE :prefix || '%'`.

Phase 2 can add embeddings and hybrid ranking behind the same service method.

### D5. MCP transport

- **Library:** Spring AI MCP server for WebMVC, with the Streamable HTTP transport at `/mcp`. Each tool is a thin adapter in `openspec.mcp` that resolves the caller's subject and roles and then calls the services.
- **Fallback:** the MCP Java SDK directly with its servlet transport, if the pinned Spring AI release does not support Boot 4.2. Compatibility is verified first (tasks 1.1).
- **Authentication:**
  - `/mcp` stays behind the existing resource-server filter chain.
  - `/.well-known/oauth-protected-resource` is added as `permitAll`. It returns the Keycloak issuer as the authorisation server (RFC 9728).
  - A 401 carries the `WWW-Authenticate: Bearer resource_metadata=...` header.
- **Keycloak client:** MCP clients use a pre-registered public client `specmorrow-mcp`, with PKCE and redirect URIs for the claude.ai connector and loopback (Claude Code, Codex). Dynamic client registration is deferred.
- **Contract:** each tool's input schema is defined in code, with `additionalProperties: false`, and is the transport contract. ADR sp-041 records this as an exception to sp-015 and requires an endpoint-level itest per tool under `src/itest`, through a real MCP client against the running app.

### D5a. Audience validation for every bearer token

**Today:** the resource server checks signature, issuer and expiry only. Any token the realm issued for any client is accepted. MCP makes this a real token-passthrough risk, because the MCP spec requires servers to reject tokens not issued for them.

**Change:**
- The JWT decoder gets a `JwtClaimValidator` on `aud` containing `specmorrow.security.audience`, combined with the default issuer and timestamp validators. The value comes from `KEYCLOAK_AUDIENCE`: required in prod, defaulting to `specmorrow-api` in dev.
- Both `specmorrow-web` and `specmorrow-mcp` get an `oidc-audience-mapper` (included custom audience `specmorrow-api`, added to the access token) in `infra/dev/keycloak/realm-specmorrow.json` and in each deployed realm.
- One audience, not one per client. The REST API and MCP are the same resource server, and roles and project access already separate what each caller may do.

**Alternatives rejected:**
- Validating `azp` against an allow-list of client IDs. That is not the OAuth audience semantics and must be edited for every new client.
- Using RFC 8707 resource indicators instead of a mapper. Keycloak support is limited, and clients send the resource parameter inconsistently.

**Ordering:** the mappers must exist in an environment before the validator ships there (see Migration Plan).

### D6. Limits enforced by one response budget

- One `ResponseBudget` (default 100,000 characters, about 25k tokens) wraps every tool result. Items are appended until the next one would exceed the budget. The response then carries `partial: true` and a `next` hint (offset, or the IDs not returned).
- Per-tool limits:
  - search: limit ≤ 25, default 10
  - related: depth ≤ 2
  - check_conflicts: draft ≤ 256 KB
  - `get_requirement`: ≤ 20 keys per call
- Characters, not tokens, because Specmorrow has no tokenizer. About 4 characters per token is close enough for clients.

### D7. Conflict checks

Input is resolved into a list of delta operations: capability, operation, key, text.
- For a PR: the latest saved revision's files.
- For a draft: the supplied path → markdown map.

Both are parsed with `RequirementAnchors`-equivalent delta parsing (now in `openspec`, see D3). Checks against the latest baseline index:

| Kind | Rule |
|---|---|
| `UNKNOWN_TARGET` | MODIFIED/REMOVED/RENAMED key not in that capability |
| `ALREADY_EXISTS` | ADDED key already in that capability |
| `DUPLICATE_ID` | an ID defined twice across baseline ∪ delta (different capability or key) |
| `CONCURRENT_CHANGE` | another open PR's delta touches the same capability + key |
| `DANGLING_REFERENCE` | an ID mentioned in delta text that is defined in neither baseline nor delta |
| `UNADDRESSED_DEPENDENT` | a baseline requirement referencing a MODIFIED/REMOVED key, not itself in the delta |

Findings are sorted by kind, then capability, then key, so output is deterministic.

Delta data for open PRs (used by `open_changes` and `CONCURRENT_CHANGE`) is parsed on demand from the saved revisions of the latest discovery. That is about 30 PRs, each parsed in milliseconds. A cache keyed on head SHA can come later if measurements show the need.

### D8. Access and redaction

Every tool except `list_projects` starts with `ProjectAccessService.requireAccess(projectRef, subject)`. `list_projects` reuses the project listing that applies the same rules (members see their projects, `ADMIN` sees all, per sp-027), so it cannot show a project that `requireAccess` would refuse. Missing and inaccessible projects map to one MCP tool error, "project not found".

For callers with only `EXTERNAL_REVIEWER`, the response mapper drops `scenarios` and the conflict-finding evidence that quotes scenario text. `ScenarioRedaction` is reused where it applies.

### D9. `propose_change` opens the PR through the project's GitHub App

**Flow.** The `openspec.mcp` adapter resolves the subject and calls a `ChangeProposalService`:
1. Check access (D8), then that the caller is the project's owner or an active member and not external-reviewer-only (SP-K-0014). An `ADMIN` who has not joined can read but not propose, matching sp-027.
2. Validate the name (`^[a-z0-9]+(-[a-z0-9]+)*$`, at most 64 characters) and the file map. Allowed paths are exactly `proposal.md`, `design.md`, `tasks.md` and `specs/<capability>/spec.md`, with the capability path validated like a baseline path. No `..`, no absolute paths, no duplicates, total at most 256 KB. All files are written as regular files (mode `100644`).
3. Run the D7 conflict check on the draft deltas. `UNKNOWN_TARGET`, `ALREADY_EXISTS`, `DUPLICATE_ID` and `DANGLING_REFERENCE` reject the request. `CONCURRENT_CHANGE` and `UNADDRESSED_DEPENDENT` are advisory and go into the PR body.
4. Claim a `change_proposal` row, unique per project, change name and content hash, before any GitHub call. If a row exists with a PR number, return that PR. A row for the same name with a different hash is "name in use" and names the existing PR.
5. With the binding's installation token: read the default branch head, check that `openspec/changes/<name>/` does not exist on it and that branch `specmorrow/<name>` does not exist, create the tree and commit on top of the head SHA, create the branch, open the PR. If opening the PR fails, delete the branch (SP-K-0016).
6. Record the PR number on the row and return number and URL.

**Why the GitHub App and not the user.** It reuses the installation-token boundary of sp-025 and the write pattern of sp-034, and needs no GitHub account or stored credential for business users. The PR body states the requester by display name (sp-032), never email or subject.

**Token scope.** `GitHubInstallationTokenService` already scopes tokens by `Purpose`. A new purpose `PROPOSE_CHANGE` requests `Contents: write` and `Pull requests: write` for the one repository of the binding. Other purposes keep their narrower scope. Specmorrow still never merges, dismisses reviews or changes settings.

**Writes are confined to one folder.** The service builds the tree from the validated map only. It adds files to the default branch's tree under `openspec/changes/<name>/` and never modifies, deletes or overwrites any existing path. This is what limits the damage of a prompt-injected or mistaken call, together with the human PR review.

**Not a PR draft.** Specmorrow's PR discovery imports open PRs, and the proposal is meant to be reviewed. A review-ready PR is the point. A proposal still cannot merge without the project's normal approvals.

**Approval of proposed PRs (SP-K-0019).** GitHub does not let an author approve its own pull request, and the App authors proposal PRs. So the sp-034 listener skips the approval when a `change_proposal` row exists for the repository and PR number, before it claims a `pull_request_approval` row. The outcome of `SP-RV-0057` is then `NONE`, not `REFUSED`, so the page shows nothing instead of "GitHub refused the approval". Decisions are saved as usual. **Decided: a human approves on GitHub.** A proposal PR merges when a person with write access approves it on GitHub, under the repository's normal branch protection. Specmorrow adds no merge gate of its own and does not change repository settings (sp-034 rule 5). Teams that today rely on the App's approval alone to satisfy a required review need a person to approve proposal PRs. This change does not depend on sp-035. If sp-035 lands, its `Specmorrow requirements` check run (rule 6) can be required in branch protection as an extra signal, without changing this change.
Not chosen: a second GitHub App that authors the PRs (project binding selects one App; extra configuration for the same result), and acting as the user through GitHub OAuth (rejected above).

**Concurrent changes.** `approve-specs-before-implementation` also narrows when the App approves (sp-035 rule 5). This change does not edit `SP-RV-0057`, to avoid a conflicting delta. SP-K-0019 states the exception, and the archive order of the two changes does not matter.

**Guided prompt.** `propose-change` is an MCP prompt, defined in code next to the tools. It is static text: interview, search and read for affected requirements, `check_conflicts`, show files and findings, wait for explicit confirmation, then call the tool. Specmorrow does not enforce the order. The enforced guards are the tool's own validation and the member confirming in their client.

**Alternatives rejected:**
- *User OAuth to GitHub.* Needs a GitHub account and token storage per business user.
- *Specmorrow stores a draft and a human promotes it.* Adds a UI and draft lifecycle for little gain over an immediately reviewable PR.
- *Updating an open proposal from chat.* Needs rules for who may update which PR. Review feedback is handled in the PR.

## Risks / Trade-offs

- **[The App cannot approve its own PR]** GitHub does not let an author approve its own pull request, so for a PR that Specmorrow opened, the sp-034 approval would get a 422 and show as refused. → Decided (D9, SP-K-0019): Specmorrow does not attempt it for PRs it opened. Such PRs are approved by a human on GitHub; no sp-035 dependency.
- **[Prompt injection or a confused assistant calls the write tool]** → The write is confined to a new folder and branch, blocking findings stop bad drafts, the member confirms in their client, and a human reviews the PR. There is no per-user limit.
- **[Spring AI release not compatible with Boot 4.2.0]** → Verify in task 1.1. Fall back to the MCP Java SDK (D5). The adapter layer is small either way.
- **[MCP client authentication differs per client: claude.ai connector, Claude Code, Codex]** → Use the standard RFC 9728 metadata and a PKCE public client. Verify against each client in the integration group. Document the setup in `docs/`.
- **[ID regex too broad or too narrow for other repositories]** → Requirements without IDs still work by key. The regex sits in one place and is covered by property-based tests (sp-012).
- **[A mention is not a dependency, so references can be noisy]** → `UNADDRESSED_DEPENDENT` is advisory. The tool output labels it as review-needed, not a blocking error.
- **[The same-transaction index makes snapshot sync fail on a parser bug]** → Use a robust parser plus property tests. The sync failure is visible and the previous baseline stays served (existing behaviour).
- **[The audience check locks out the frontend or other realm clients whose tokens lack `specmorrow-api`]** → Deploy the mappers first, then the validator. Users with access tokens issued before the mapper existed get a 401 until their next refresh (one access-token lifetime). Rollback is a redeploy of the previous version. The validator has no off switch, by design.
- **[Assistants or users paste restricted data into drafts]** → Drafts are processed in memory only and never stored or logged. The tool descriptions state that drafts must contain spec text only.

## Migration Plan

1. Deploy the Liquibase changesets that add the index tables (additive).
2. The backfill runner indexes each project's latest snapshot at startup. It is idempotent: it skips snapshots that are already marked complete.
3. In each environment's realm, **before** deploying the backend:
   - add the `specmorrow-api` audience mapper to `specmorrow-web`
   - create the `specmorrow-mcp` public client (PKCE, redirect URIs, same mapper)
   - set `KEYCLOAK_AUDIENCE=specmorrow-api`
   Check with a fresh frontend login that the decoded access token's `aud` contains `specmorrow-api`.
4. Before enabling `propose_change` for a repository, the owner of its GitHub App installation accepts the new `Contents: write` and `Pull requests: write` permissions. Until then, proposals for that project are refused as a configuration problem (SP-K-0016) and the read tools still work. The write tool is also gated by `specmorrow.mcp.propose.enabled`.
5. **Rollback:** disable the MCP endpoint by property (`specmorrow.mcp.enabled=false`), or only the write tool (`specmorrow.mcp.propose.enabled=false`). The index tables are inert without it. Later removal follows sp-021 staged schema removal. Pull requests already opened stay open.

## Open Questions

- The exact claude.ai connector redirect URI and whether the org admin allows custom connectors. This is environment configuration and does not change the design.
