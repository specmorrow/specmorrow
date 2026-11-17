## 1. API contract

- [x] 1.1 Add `delete` (`deleteProject`) to `openapi/paths/projects/project.yaml`: `ProjectRefParam`, `IdempotencyKeyParam`, responses 204/401/403/404/409; regenerate Java and TypeScript clients (sp-015)
- [x] 1.2 Add `DeleteProjectTest` integration class skeleton with the nested display name `./gradlew check` expects (sp-001, sp-003)

## 2. Backend removal (TDD: failing test first per task)

- [x] 2.1 Define `ProjectRemovalListener` in the project module (`void projectRemoved(Project project, Instant at)`)
- [x] 2.2 Project module: soft-delete active `ProjectMember` rows for the project (reason `ARCHIVED`)
- [x] 2.3 OpenSpec module listener: soft-delete the active `GitHubRepositoryBinding` of the project (as disconnect does)
- [x] 2.4 Review module listener: soft-delete `RequirementDecision`, `ChangeRequestThread`, `ChangeRequestMessage`, `ReviewMention`, `ChangeRequester` rows of the project
- [x] 2.5 Add `ProjectRepository` lookup by internal ref including removed rows, used only by removal replay
- [x] 2.6 Implement `ProjectMutationService` (sp-004): authorize `ADMIN` (403 for non-admin with access, 404 without), claim `project:remove` with fingerprint (sp-013), lock project, soft-delete it, call every listener, save `ProjectOperationOutcome`; replay verifies outcome project; already-removed without replay returns 404
- [x] 2.7 Wire `deleteProject` in `ProjectController`, passing caller subject, admin flag and idempotency key

## 3. Removed projects never leak

- [x] 3.1 `PullRequestApprovalSubmitService` resolves only an active binding; a queued approval for a removed project is dropped (already true; `GitHubConnectionProjectRemovalTest` pins the binding archival)
- [x] 3.2 Confirm `PullRequestSweepService` and `GitSourceCacheCleanupService` iterate only active bindings (already true via `findAllByDeletedAtAfterOrderByIdAsc`)
- [x] 3.3 Audit My reviews, mentions and analytics queries; add a removed-project filter where a query does not already read only soft-deleted-aware rows (audit: `ReviewMentionRepository` queries already require `project.deletedAt > now`; analytics is built in the frontend from the project list; no change needed)

## 4. Integration tests (`src/itest`)

- [ ] 4.1 `DeleteProjectTest`: admin removes project → 204; project gone from list and `getProject` 404; member and non-member admin both allowed
- [ ] 4.2 `DeleteProjectTest`: owner without `ADMIN` → 403, outsider → 404, unauthenticated → 401, already removed → 404
- [ ] 4.3 `DeleteProjectTest`: after removal, snapshot, spec, change, decision, thread and requirement-version reads return 404; rows still exist with `deleted_at` set
- [ ] 4.4 Cross-project test: two projects, remove one; My reviews, mentions and analytics contain only the other
- [ ] 4.5 `DeleteProjectIdempotencyTest`: replay with same key → 204 and no second change; key whose outcome belongs to another project → 404

## 5. Frontend

- [x] 5.1 Add a Remove project section (`ProjectRemoval` component) with "Remove project" (`variant="danger"`, `aria-haspopup="dialog"`) to the Settings edit form, only for manageable projects
- [x] 5.2 Add `ds-dialog` confirmation "Remove <name>?" with consequence text, Cancel and Remove project; confirm button disabled while pending; `ds-alert` on failure
- [x] 5.3 On success close dialog and form and reload the project list; if the removed project is open in the shell, return to the overview
- [x] 5.4 Component tests: dialog opens without a request; cancel/Escape/backdrop send nothing; confirm calls `deleteProject`; failure keeps dialog with error; non-admin sees no action
- [x] 5.5 Document the Danger zone pattern in `frontend/src/design-system/README.md` if no existing section covers destructive confirmation

## 6. Verification

- [x] 6.1 `openspec validate remove-project`
- [ ] 6.2 `./gradlew check` and `./gradlew integrationTest` (stop local prod postgres first, see itest env leak note)
- [x] 6.3 `npm test` and `npm run build` in `frontend/`
- [ ] 6.4 Browser check: remove a test project end to end, confirm cancel path leaves it intact
