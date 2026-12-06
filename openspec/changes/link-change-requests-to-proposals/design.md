# Design

## Context

See proposal.md (Why) and the specs for the requirements. Current state:

- `ChangeRequestThread` (`review.entity`) has an `internalRef` minted by `@GeneratedInternalRef` (`service-internal-reference`): type code, initiator, `yyMMdd`, 9-digit id and a check digit. It is exposed as `ref` and is the URL handle.
- `ChangeProposal` (`openspec.entity`) holds project, repository, name, `content_hash`, requester and `pull_request`. `ChangeProposalClaimService` claims by project, repository and name with the hash, which is how a repeat returns the same pull request (`SP-K-0013`).
- `ChangeProposalTools` holds the `propose_change` tool and the `propose-change` prompt. `SpecKnowledgeTools` holds the read tools. ADR sp-041 requires an endpoint-level itest per tool and prompt, and that every tool enforces sp-017, sp-019 and sp-027.
- Thread reads already compute `outdated` and the text at request time (`ChangeRequestThreadQueryService`).

## Goals / Non-Goals

**Goals:**
- A change request can be named in one short token that survives copy and paste.
- The MCP side reads the thread itself, so access is checked per call and no thread text travels through the prompt or the UI.
- Reuse the existing interview, conflict check and pull request path unchanged.

**Non-Goals:**
- Changing the thread status when a linked pull request merges or closes. `reconcile-merged-pr-approvals` is already changing how merged pull requests are handled, and an automatic status move needs its own rule for what "addressed" means. The thread lists the pull requests; a person moves the status.
- Numbering discussions, or proposing from a discussion.
- A server-side interview or an LLM inside Specmorrow.
- Deep links that start an AI client. No client offers one that works across Claude, Codex and the connector.

## Decisions

**D1. A separate per-project `number`, not the `ref`.** The `ref` is 25 digits and global, and `service-internal-reference` forbids changing its format in place. A new column `number` (integer) on `change_request_thread` with a unique index on `(project_id, number)` is shown as `CR-` plus the number zero-padded to four digits. Alternative: shorten or alias the `ref`. Rejected: it breaks every URL and event that carries it.

**D2. Allocation by a counter row per project.** A `project_change_request_counter` row (`project_id`, `last_number`) is incremented with `UPDATE ... RETURNING` in the transaction that inserts the thread. This never reuses a number, even after a rollback elsewhere, and needs no table scan. Alternative: `MAX(number)+1` under a lock. Rejected: it can reuse the number of a deleted thread and serialises on the whole table's index.

**D3. Backfill in the changeset.** The Liquibase changeset adds the nullable column, numbers existing `CHANGE_REQUEST` threads per project by `created_at, id`, seeds the counters, then adds the unique index. The column stays nullable because discussions have none; a check constraint says `kind = 'CHANGE_REQUEST'` exactly when it is set.

**D4. `get_change_request` resolves by project and number alone.** The thread already carries its repository and optional pull request, so the tool needs no snapshot or source argument. It reuses `ProjectAccessService`, the external-reviewer redaction and the non-disclosing 404 of the thread API, and maps all failure causes to one answer (sp-019). Input is parsed leniently: case-insensitive, optional `CR-`, optional leading zeros, digits only after that, so an arbitrary string never reaches a query. Nothing from the thread is logged.

**D5. The prompt takes `changeRequest` first.** Claude Code passes prompt arguments positionally, so the command a person pastes is `/mcp__specmorrow__propose-change CR-0042`. That only works if `changeRequest` is the first argument; `idea` becomes the second. This reorders arguments of a prompt that shipped on 2026-12-06, so a caller who passed `idea` positionally would now send it as the number. A value that is not a valid number is refused with a message that says to pass the idea second. Alternative: keep `idea` first and show `... "" CR-0042` in the UI. Rejected: error-prone to copy and hard to read.

**D6. The prompt carries only the number.** The prompt text tells the assistant to call `get_change_request` first. Putting the thread in the prompt would bypass the per-call access check and would put the text in the client's prompt list.

**D7. The link is a nullable `change_request_id` on `change_proposal`.** A thread can have several proposals (a new name after a refusal), so the foreign key sits on the proposal. The thread read joins it and returns the pull request numbers. The number is part of the hashed content, and `propose_change` validates the thread (same project, `CHANGE_REQUEST`, `OPEN`, readable by the caller) before it claims anything, so a bad number creates no branch. Alternative: a column on the thread. Rejected: one thread, one pull request, with no room for a retry under a new name.

**D8. The pull request description names the number only.** `body(...)` adds one line, `Answers change request CR-0042`, and nothing from the thread, because the body is public to the repository.

**D9. The UI action is a dialog.** "Turn into a change proposal" opens the existing `Dialog` with the command and a copy action, plus one sentence for clients without prompts: "Ask your assistant to use the Specmorrow propose-change prompt for CR-0042". It is shown to members who can write (`project.member`, as for replies). The client cannot see the realm role, so an external reviewer who is also a member sees the command and `propose_change` refuses them (`SP-K-0014`); the spec says so.

**D10. ADR sp-041 is amended, not replaced.** A new rule 6 records the second read-by-reference tool and the optional link on the one write, and states that the tool inherits rule 2.

## Risks / Trade-offs

- [Reordering the prompt arguments breaks an early caller] → The prompt shipped one day ago; a non-number first argument gets a message that names the new order (D5), and `docs/mcp.md` shows both forms.
- [A hot project serialises on its counter row] → Change requests are human-paced; the row is held only for the insert.
- [The number is guessable] → It grants nothing: every read re-checks project access and answers with one non-disclosing 404.
- [A stale thread is proposed] → The tool returns `outdated` and both texts, and the prompt tells the assistant to say so.
- [Backfill ordering differs between environments] → It orders by `created_at, id`, which is stable.

## Migration Plan

1. Deploy the changeset (column, counter table, backfill, constraint). It is additive; the old code ignores the column.
2. Deploy the backend and frontend together. The OpenAPI change only adds fields.
3. Rollback: the previous image runs against the new schema. The column, table and the `change_request_id` link can stay.
