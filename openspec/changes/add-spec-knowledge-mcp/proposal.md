# Proposal

## Why

Teams want to discuss a proposed change against the full synced baseline: find the requirements it touches, spot conflicts with the baseline and with other open changes, and surface the questions to settle first. The target repository has about 1,700 requirements in 103 capabilities, roughly 825k tokens. That is too large to give an assistant in one prompt. Specmorrow already stores every baseline snapshot and open change PR, so it can serve precise, size-bounded slices of them.

Anthropic does not allow subscription logins to power a third-party backend. So phase 1 adds no LLM to Specmorrow. Instead, people chat from their own Claude or Codex client, and Specmorrow provides the knowledge and deterministic checks as tools over the Model Context Protocol (MCP).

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
- Expose a remote, authenticated MCP endpoint with read-only tools:
  - `catalogue`
  - `search_requirements` (full-text search; no embeddings yet)
  - `get_requirement`
  - `read_spec`
  - `related`
  - `open_changes`
  - `check_conflicts`
- Enforce response-size limits in the tool layer. When a response is cut short, it says so and tells the client how to fetch the rest.
- Apply the existing project access and external-reviewer scenario redaction to every tool.
- Accept only bearer tokens issued for Specmorrow by requiring the configured `aud` audience. This applies to the REST API as well as `/mcp`, and closes the gap where any token from the realm was accepted. **BREAKING** for any client whose tokens lack the audience, so Keycloak client mappers must be deployed first.
- `/mcp` requires authentication and `/.well-known/oauth-protected-resource` is public. Today, non-API routes are permitted by default.
- No change to existing REST endpoint shapes or UI.

## Capabilities

### New Capabilities

- `spec-knowledge`: the requirement index, reference edges, deterministic conflict checks for a proposed change, and their exposure as access-controlled, size-bounded MCP tools for AI clients.

### Modified Capabilities

- `service-keycloak`: JWT validation also requires the Specmorrow audience. The authentication boundaries add `/mcp` (protected, with a metadata challenge) and protected-resource metadata (public).

## Impact

- **Backend:** new index tables (Liquibase) and parsing at baseline snapshot save in the `openspec` module. New read and conflict-check services. A new MCP transport adapter.
- **Dependencies:** an MCP server library (Spring AI MCP server for WebMVC, or the MCP Java SDK), pinned to an exact version per sp-022.
- **Security:** the MCP endpoint uses the existing Keycloak resource server (sp-017). It publishes OAuth protected-resource metadata so MCP clients can find Keycloak. A new public Keycloak client `specmorrow-mcp` is needed. An audience mapper (`specmorrow-api`) is added to both it and `specmorrow-web`. A new required production setting `KEYCLOAK_AUDIENCE` is added.
- **ADRs:**
  - New `sp-030` records MCP as a tool contract outside the OpenAPI contract, as an exception to sp-015, with its testing and access rules.
  - The `spec-prefixes.conf` and sp-009 registry gain the `SP-K` prefix.
- **Data:** only spec content is served, never restricted data. Chat content stays in the user's client and is never stored by Specmorrow.
