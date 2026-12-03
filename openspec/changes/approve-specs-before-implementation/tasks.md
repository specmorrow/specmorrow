## 1. Decision record

- [x] 1.1 Write ADR `docs/adr/sp-035-approve-specs-before-implementation.md` (proposed), revised after the business analyst and engineering reviews. Link it from sp-026, sp-034 and `docs/adr/README.md`.
- [x] 1.2 Link sp-035 from sp-025 and sp-029 (token scope).

## 2. Provenance at sync (`SP-O-0011`)

- [ ] 2.1 Liquibase: table `snapshot_merged_pull_request`; PR revision columns `base_snapshot_id`, `base_state`, `openspec_only`.
- [ ] 2.2 Default-branch sync records merged PRs per snapshot. `containsMerge` propagates errors; record `UNRESOLVED` on failure.
- [ ] 2.3 PR sync and default-branch sync resolve each open head's base snapshot (`merge-base`, then a `rev-list` walk to the first snapshot commit, filtered by `repositoryId`).
- [ ] 2.4 Unit tests for resolution: merged, not merged, long-lived branch, unavailable cache.

## 3. Outcome rule (`SP-RV-0063`, `SP-RV-0064`, `SP-RV-0062`)

- [ ] 3.1 `RequirementDecisionQueryService`: candidates from stored provenance; newest `decided_at` wins; all outcomes; `origin` on each derived decision; replace `putIfAbsent`.
- [ ] 3.2 Archive move keeps every outcome; active-change outcomes reach the baseline after archive.
- [ ] 3.3 `RequirementDecisionQueryService` lists derived decisions with origin.
- [ ] 3.4 OpenAPI: `origin` on decision DTOs; regenerate.

## 4. Approvers (`SP-P-0023`, `SP-RV-0066`)

- [ ] 4.1 Liquibase: membership `approver` (existing rows true); entity, DTO, admin update operation.
- [ ] 4.2 `RequirementDecisionMutationService`: 403 `approver-required` for APPROVED from a non-approver who is not the requester.

## 5. App approval gate (`SP-RV-0057`, `SP-RV-0058`)

- [ ] 5.1 Discovery computes `openspec_only` from `filename` and `previous_filename`; a truncated list counts as false.
- [ ] 5.2 `publishWhenApproved` requires `openspec_only`; the review body names origins.
- [ ] 5.3 The confirmation text follows `SP-RV-0058`.

## 6. Requirements check (`SP-RV-0065`, `SP-O-0010`)

- [ ] 6.1 Liquibase: connection `requirements_check`; table `pull_request_check` (unique repository and head SHA).
- [ ] 6.2 Event `RequirementsCheckDue` from every trigger in design decision 5; a coalescing listener; least-passing state per head SHA; never downgrade on `UNRESOLVED`.
- [ ] 6.3 `GitHubFeignClient` check-run create and update; a write service; refused rows retried at sync; stale runs recreated.
- [ ] 6.4 Disabling completes open runs `neutral`; connection update operation for owner or `ADMIN`.

## 7. Discovery and GitHub hygiene (`SP-O-0012`, `SP-O-0013`)

- [ ] 7.1 Per-PR isolation in `PullRequestImportService`; code-only heads only in `pull_request_check`; closed PRs settled once.
- [ ] 7.2 The sweep syncs the default branch when its head moved.
- [ ] 7.3 `GitHubOutboundCallService`: 403 with `Retry-After` is a rate limit.
- [ ] 7.4 `GitHubInstallationTokenService`: scoped tokens per purpose and repository.

## 8. Verify external behaviour

- [ ] 8.1 Against GitHub's documentation, confirm:
  - check runs on fork PR heads;
  - `neutral` satisfying a required check;
  - the 14-day stale rule;
  - whether an App's approval counts toward required reviews;
  - token `permissions` scoping.

  Adjust the design if any differs.

## 9. Frontend

- [ ] 9.1 Check toggle; approver toggle in member settings; hide Approve for non-approvers.
- [ ] 9.2 "Decided in PR #42 by …" labels; derived decisions in history.
- [ ] 9.3 `READY`, `IN_IMPLEMENTATION` and `CANCELLED` badges, and the "Ready for implementation" filter (`SP-RV-0068`).

## 10. Tests

- [ ] 10.1 Endpoint itests for every scenario of `SP-RV-0063` to `SP-RV-0068`, the modified `SP-RV-0057`, `SP-RV-0058` and `SP-RV-0062`, `SP-O-0010` to `SP-O-0013`, and `SP-P-0023`, with Git fixtures and WireMock check-run and review stubs.
- [ ] 10.2 Frontend specs for toggles, labels, states and the confirmation.
- [ ] 10.3 Add `verification.md` mapping each scenario to its test.

## 11. Docs and verify

- [ ] 11.1 `docs/github-openspec.md`:
  - the two-PR flow and roles (requester approves, author merges after the check passes, merge = hand-off, example Action);
  - the required check, with "Dismiss stale pull request approvals";
  - `Checks: write`;
  - rollback.
- [ ] 11.2 A reviewer guide: when to use single-PR or two-PR; branch from the default branch after the specification merges; edited requirements need approval again.
- [ ] 11.3 Release notes: BREAKING for single-PR teams; approvers migrated to every existing member.
- [ ] 11.4 Run `openspec validate approve-specs-before-implementation`, `./gradlew check`, `./gradlew integrationTest`, `npm test` and `npm run build`.
