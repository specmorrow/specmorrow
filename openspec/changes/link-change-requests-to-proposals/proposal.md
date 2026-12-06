# Proposal

## Why

A member who requests a change in the UI records a thread (`SP-C-0001`) and nothing else. A pull request that carries the change can only be started in an AI client through the `propose-change` prompt (`SP-K-0015`), and that prompt knows nothing about the thread, so the member retells the request from scratch. The thread `ref` cannot bridge the two: it is a 25-digit checksummed URN, not something a person copies into a client.

## What Changes

- Each change-request thread gets a short, per-project number such as `CR-0042`, shown in the UI with a copy action. The existing `ref` stays unchanged.
- A new read tool `get_change_request` returns a change request by project and number, for the caller's own access.
- The `propose-change` prompt takes an optional change request number, loads the thread first and starts the interview from it.
- `propose_change` takes an optional change request number, names it in the pull request description, and records the pull request against the thread.
- The thread shows the pull requests proposed for it, and offers "Turn into a change proposal" on an open change request, which shows the command to run.
- ADR sp-041 is amended: one more read tool, and an optional link on the one write.

Out of scope: moving the thread status when the pull request merges or closes (see design, Non-Goals).

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `comment`: change-request numbers, the "Turn into a change proposal" action, and the proposed pull requests shown on a thread.
- `spec-knowledge`: the `get_change_request` tool, the seeded prompt, and the optional link on `propose_change`.

## Impact

- **Backend:** `review` (thread entity, number allocation, query service, DTO), `openspec` (MCP tools and prompt, `ChangeProposalService`, `ChangeProposal`), one Liquibase changeset with a backfill.
- **API:** `ChangeRequestThreadDto` gains `number` and `proposals`. No new operation.
- **MCP contract:** one new tool, two optional arguments. Existing calls keep working, except that the prompt's positional arguments change order (design D5).
- **Frontend:** thread card and side panel.
- **Docs:** ADR sp-041, `docs/mcp.md`, the landing page text on change proposals.
