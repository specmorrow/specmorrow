## Context

`Project` already extends `AbstractModifyEntity` and every project lookup goes through `ProjectRepository.findByInternalRefAndDeletedAtAfter`, so a soft-deleted project is already invisible to `ProjectAccessService`. What is missing is an operation that sets the deletion and removes the linked records. sp-020 makes soft deletion the rule and says a deletion SHALL NOT cascade automatically: linked-data deletion must be coordinated explicitly.

Project-linked entities today:

| Module | Entity | Has `deleted_at` | Removal action |
|---|---|---|---|
| project | `ProjectMember` | yes | soft delete, reason `ARCHIVED` |
| openspec | `GitHubRepositoryBinding` | yes | soft delete (same as disconnect) |
| openspec | `OpenSpecSnapshot`, files, prior specs | no | stay, unreachable via project |
| openspec | `PullRequestRevision`, sync state/outcome (keyed by binding id) | yes | stay, like a disconnect; unreachable once the binding is removed |
| review | `RequirementDecision`, `ChangeRequestThread`, `ChangeRequestMessage`, `ReviewMention`, `ChangeRequester` | yes | soft delete |
| review | `PullRequestApproval`, operation outcomes | no | keep; never read without an active project |

Cross-project reads (My reviews, mentions, analytics) and the scheduled `PullRequestSweepService` do not all start from `ProjectAccessService`, so they are the places a removed project could leak.

Applicable ADRs: sp-004 (one mutation and one query service per aggregate), sp-011 (internal ref only at the boundary), sp-013 (idempotency key content verification), sp-014 (modular monolith), sp-015 (OpenAPI first), sp-019, sp-020, sp-021, sp-027 (`ADMIN` grants access), sp-001/sp-003/sp-008 (test structure, itest helpers, fixtures), sp-023 (design system).

## Goals / Non-Goals

**Goals:**
- `DELETE /projects/{projectRef}` for administrators, idempotent with an optional key.
- One transaction removes the project and every linked record that has `deleted_at`.
- No read path or background job touches a removed project.
- Settings action guarded by a `ds-dialog` confirmation.

**Non-Goals:**
- Physical purge or right-of-erasure handling (separate retention operation per sp-020).
- Restoring a removed project.
- Adding `deleted_at` to snapshots or other create-only tables.
- Typing the project name to confirm.
- A remove action in the project list rows or project overview.

## Decisions

**Soft delete with explicit per-module cascade.** `ProjectMutationService` (project module, sp-004) authorizes, claims the idempotency key, locks the project, deletes it, then calls one removal port per module: `openspec` removes its binding (as a disconnect does), `review` removes decisions, threads, messages, mentions and requesters, `project` removes memberships. Each module loads its own active rows for the project and calls `delete(at, ARCHIVED)` on each, so no module reaches into another's tables (sp-014). Entity deletes, not bulk JPQL `UPDATE`, because a bulk update bypasses Envers revisions and the `@PreUpdate` that stamps `deleted_by` (sp-020). Alternative: bulk `UPDATE` — faster on large projects, rejected for losing audit history. Alternative: JPA cascade on `Project` — rejected, sp-020 forbids implicit cascade and the associations are not mapped from `Project`. Alternative: hard delete — rejected by sp-020.

The project module calls the other modules through small interfaces it defines (e.g. `ProjectRemovalListener`) implemented in `openspec` and `review`, so `project` keeps no compile-time dependency on them. Alternative: Spring `ApplicationEvent` with `@TransactionalEventListener(BEFORE_COMMIT)` — equivalent, but an interface list makes the participants explicit and testable.

**Snapshots stay unreachable, not deleted.** Every snapshot, spec, change and requirement-version read resolves the project through `ProjectAccessService` first, which already filters removed projects. Adding `deleted_at` to snapshot tables would mean a Liquibase migration for no visible behaviour change.

**Cross-project reads already filter on the project.** Audit result: the My reviews / mentions queries in `ReviewMentionRepository` already require `project.deletedAt > now`; analytics is computed in the frontend from the caller's project list; `PullRequestSweepService` and `GitSourceCacheCleanupService` iterate `findAllByDeletedAtAfterOrderByIdAsc` bindings; `PullRequestApprovalSubmitService` resolves only an active binding. Soft-deleting the project and its binding therefore stops every cross-project read and background job without query changes; integration tests pin this.

**Idempotent replay after removal.** The normal access check returns 404 once the project is removed, which would break replay. The removal service therefore resolves the project by internal ref including removed rows, requires `ADMIN` (non-admins keep the existing 403/404 behaviour through `ProjectAccessService` on active projects), claims `project:remove` with a fingerprint of the ref, and on replay verifies the stored `ProjectOperationOutcome` belongs to that project before returning 204. Without a replay, an already-removed project returns 404. Outcomes reuse `ProjectOperationOutcome` with a null member.

**Response is 204, 403, 404.** Matches `removeProjectMember`. No request body.

**Frontend.** The edit form gets a "Danger zone" section at the bottom, shown only when the project response says it is manageable. "Remove project" (`dsButton variant="danger"`, `aria-haspopup="dialog"`) opens `<ds-dialog title="Remove {{name}}?">` with the consequence text, a `ds-alert` for errors, and Cancel / Remove project buttons. On success the workspace reloads projects and closes the form. Uses existing `Dialog`, `Alert`, button variants (sp-023); no new design-system component.

## Risks / Trade-offs

- [A future project-linked table is missed by removal] → each module's removal listener has a service test listing its tables; the design table above is the checklist.
- [A cross-project query forgets the filter and leaks a removed project's figures] → integration test seeds two projects, removes one, and asserts My reviews, mentions and analytics only contain the other.
- [Long transaction on big projects] → accepted: entity-level deletes keep the audit trail; projects hold hundreds, not millions, of review rows.
- [Outbox approval sent after removal] → submit service checks for an active binding; covered by a service test.
- [Accidental removal] → confirmation dialog and soft delete; restore is possible by a database operation, not from the workspace.

## Migration Plan

No schema change expected. Deploy backend and frontend together; rollback is a code revert because removed rows only have `deleted_at` set, which the previous version already filters.

## Open Questions

- Is a removed project's `internalRef` ever reusable? Assumed no: refs are server-generated and unique, so the question does not arise.
