## 1. API contract

- [x] 1.1 Add `resources/projects/pull-request-approval.yaml` (`GET`, `getPullRequestApproval`, tag Review, `bearerAuth`, `x-security: enforced`, `ProjectRefParam`, `commitSha`, required `pullRequest` and `sourceRepository`, 200 and 404) and `schemas/PullRequestApprovalDto.yaml` (`status`: `NONE`, `SUBMITTED`, `SKIPPED`, `REFUSED`). Register both in `specmorrow.yaml` and regenerate the Java and TypeScript clients.

## 2. Backend read

- [x] 2.1 Add a finder on `PullRequestApprovalRepository` by repository id, PR number and head SHA.
- [x] 2.2 Add `PullRequestApprovalQueryService` in the review module: resolve the PR source with the same scope check and non-disclosing 404 as `listChangeReviews`, look up the row for the snapshot's repository id, PR number and saved head SHA, and map no row to `NONE`.
- [x] 2.3 Implement `getPullRequestApproval` in the review API controller and delegate to the read service.

## 3. Frontend

- [x] 3.1 Add `tone="success"` to `ds-alert` (role `status`, success colour tokens), with a spec and a README entry.
- [x] 3.2 In `ProjectOverview.recordDecision`, for a PR source, compare the PR's summaries before and after the response with the `publishWhenApproved` rule, and on the transition to fully approved set the confirmation and local `sending` state for that PR and head.
- [x] 3.3 Render the confirmation: "All requirements of PR #N are approved. Specmorrow will approve the pull request on GitHub.", with "Back to changes" (closes the files and emits `sectionChange('changes')`) and a dismiss control. No focus move, no redirect.
- [x] 3.4 Read `getPullRequestApproval` when a PR change opens and after the confirmation closes. Show "Approved on GitHub", "Not sent to GitHub: the pull request was closed, merged or changed", "GitHub refused the approval", or "Sending approval to GitHub" (local flag and `NONE`). Show nothing for `NONE` otherwise.

## 4. Tests

- [ ] 4.1 Add itest class `GetPullRequestApprovalTest` with nested display name `getPullRequestApproval`, covering every `SP-RV-0059` API scenario: `SUBMITTED`, `REFUSED`, `SKIPPED`, `NONE` for a new head, `SUBMITTED` kept after a change request, and 404 for a non-member, an unknown snapshot and an unknown PR source.
- [x] 4.2 Add `project-overview` specs for each `SP-RV-0058` scenario (last requirement approved, Back to changes, not yet fully approved, already fully approved, baseline) and for the `SP-RV-0059` page texts, including "Sending" after the completing decision.
- [x] 4.3 Add `verification.md` mapping each scenario to its test.

## 5. Verify

- [ ] 5.1 Run `openspec validate confirm-pr-approval`, `./gradlew check`, `./gradlew integrationTest`, `npm test` and `npm run build`.
- [ ] 5.2 Browser check on a PR source: approve the last requirement, see the confirmation, use "Back to changes", reopen the change and see the GitHub status.
