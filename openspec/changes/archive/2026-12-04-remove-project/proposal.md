## Why

Administrators can create and rename projects but cannot remove one. Test projects, mistakes and retired repositories stay in every project list, keep syncing from GitHub, and keep their reviews in cross-project views. A removal action is needed, and because it takes the project's specs and reviews with it, it must ask for confirmation first.

## What Changes

- New `DELETE /projects/{projectRef}` (`deleteProject`) for callers with the `ADMIN` role. It accepts an optional `Idempotency-Key` like the other project mutations.
- Removing a project soft-deletes it (sp-020) and explicitly removes its linked data in the same transaction: memberships, the GitHub repository connection, requirement decisions, change-request and discussion threads with their messages, review mentions and change requesters. Saved OpenSpec snapshots (the project's specs and changes) become unreadable because every read resolves an active project first.
- A removed project disappears from project lists, the overview, Settings, My reviews, mentions and analytics. Its project URL returns not found. Scheduled GitHub PR sync stops for it.
- Settings → Projects → Edit project gets a "Remove project" action for administrators. It opens a confirmation dialog that names the project and states what is removed. Nothing is removed until the administrator confirms; Cancel, Escape and the backdrop close the dialog without change.
- No physical purge. Data stays in the database as sp-020 requires; a purge would be a separate retention operation.

## Capabilities

### New Capabilities

_None._

### Modified Capabilities

- `project`: adds `SP-P-0021` (administrator removes a project and its linked data) and `SP-P-0022` (Settings removal with a confirmation dialog); `SP-P-0004` extends idempotency keys to project removal.

## Impact

- OpenAPI: `resources/projects/project.yaml` gains a `delete` operation; generated Java/TypeScript clients regenerate.
- Backend: new `ProjectMutationService` (sp-004) in `project`; removal helpers in `openspec` and `review` modules for their own linked records; cross-project reads (My reviews, mentions, analytics, PR sweep, PR approval outbox) must exclude removed projects.
- Persistence: no new columns expected. Linked entities already carry `deleted_at`; snapshots stay unreachable through the project.
- Frontend: `workspace-page` Settings edit form, `ds-dialog` confirmation, project list refresh.
- Tests: `DeleteProjectTest` integration class (required by `./gradlew check`), service tests, frontend component tests.
