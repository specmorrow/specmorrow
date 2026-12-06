# Proposal

## Why

Teams want to discuss a proposed change against the full synced baseline: find the requirements it touches, spot conflicts with the baseline and with other open changes, and surface the questions to settle first. The target repository has about 1,700 requirements in 103 capabilities, roughly 825k tokens. That is too large to give an assistant in one prompt. Specmorrow already stores every baseline snapshot and open change PR, so it can serve precise, size-bounded slices of them.

Anthropic does not allow subscription logins to power a third-party backend. So phase 1 adds no LLM to Specmorrow. Instead, people chat from their own Claude or Codex client, and Specmorrow provides the knowledge and deterministic checks as tools over the Model Context Protocol (MCP).

The conversation should not end in a chat window. Business users want to describe a change, answer the assistant's clarifying questions, and, once everything is clear, have a pull request appear in Specmorrow for review. So the same endpoint also offers one write tool that turns the agreed draft into a change pull request in the project's repository. Specmorrow's existing PR discovery then shows it like any other open change.

## What Changes

- Build a structural requirement index from each saved baseline snapshot. Each entry holds the capability, requirement ID (when present), title, requirement text, scenarios and content hash.
- Record a reference edge when one baseline requirement mentions another requirement's ID.
- Add deterministic conflict checks for a proposed change, whether it is an open change PR or draft delta text:
  - a modified, removed or renamed requirement that is missing from the baseline
  - an added requirement that already exists
  - a duplicate requirement ID
  - a requirement also touched by another open change
  - a reference to an unknown requirement ID
  - a baseline requirement that depends on a modified or removed requirement but is not addressed by the change
- Expose a remote, authenticated MCP endpoint with eight read-only tools:
  - `list_projects`
  - `catalogue`
  - `search_requirements` (full-text search; no embeddings yet)
  - `get_requirement`
  - `read_spec`
  - `related`
  - `open_changes`
  - `check_conflicts`
- Add one write tool, `propose_change`, and one MCP prompt, `propose-change`:
  - The prompt guides the assistant through an interview: why, scope, affected requirements, open questions. It tells the assistant to ask until nothing is unclear, run `check_conflicts`, and call `propose_change` only after the user confirms.
  - The tool takes the drafted change files, validates them, and opens a pull request against the project's default branch. The files live only under `openspec/changes/<name>/`. Blocking findings reject the request. Advisory findings go into the PR description.
  - The pull request is created by the project's GitHub App, and its description names the requesting member by display name.
  - Only the project's owner or an active member who is not an external reviewer may propose. An administrator who has not joined the project may read but not propose (sp-027). A repeated call with the same content returns the existing PR.
- Enforce response-size limits in the tool layer. When a response is cut short, it says so and tells the client how to fetch the rest.
- Apply the existing project access and external-reviewer scenario redaction to every tool.
- Accept only bearer tokens issued for Specmorrow by requiring the configured `aud` audience. This applies to the REST API as well as `/mcp`, and closes the gap where any token from the realm was accepted. **BREAKING** for any client whose tokens lack the audience, so Keycloak client mappers must be deployed first.
- `/mcp` requires authentication and `/.well-known/oauth-protected-resource` is public. Today, non-API routes are permitted by default.
- No change to existing REST endpoint shapes or UI.

## Capabilities

### New Capabilities

- `spec-knowledge`: the requirement index, reference edges, deterministic conflict checks for a proposed change, their exposure as access-controlled, size-bounded MCP tools for AI clients, and turning an agreed draft into a change pull request.

### Modified Capabilities

- `service-keycloak`: JWT validation also requires the Specmorrow audience. The authentication boundaries add `/mcp` (protected, with a metadata challenge) and protected-resource metadata (public).

## Impact

- **Backend:** new index tables (Liquibase) and parsing at baseline snapshot save in the `openspec` module. New read and conflict-check services. A new MCP transport adapter. A new proposal service with a GitHub write client (branch, commit, pull request) and a table that makes a repeated proposal return the same PR.
- **Dependencies:** an MCP server library (Spring AI MCP server for WebMVC, or the MCP Java SDK), pinned to an exact version per sp-022.
- **Security:** the MCP endpoint uses the existing Keycloak resource server (sp-017). It publishes OAuth protected-resource metadata so MCP clients can find Keycloak. A new public Keycloak client `specmorrow-mcp` is needed. An audience mapper (`specmorrow-api`) is added to both it and `specmorrow-web`. A new required production setting `KEYCLOAK_AUDIENCE` is added.
- **GitHub permissions:** the project's GitHub App needs `Contents: write` and `Pull requests: write`. Today it has `Contents: read` and only reviews PRs (sp-025 rule 3, sp-034). Each installation must accept the new permissions before `propose_change` works there.
- **ADRs:**
  - New `sp-041` records MCP as a tool contract outside the OpenAPI contract, as an exception to sp-015, with its testing and access rules. It also records the one write: a change PR created by the GitHub App, which amends sp-025 rule 3 and sp-034 rules 1 and 5. (`sp-030` is already taken.)
  - The `spec-prefixes.conf` and sp-009 registry gain the `SP-K` prefix.
- **Data:** only spec content is served, never restricted data. Chat content stays in the user's client and is never stored by Specmorrow. The only thing stored is the proposed files' content hash, with the resulting PR number, so a repeated call can return the same PR.
