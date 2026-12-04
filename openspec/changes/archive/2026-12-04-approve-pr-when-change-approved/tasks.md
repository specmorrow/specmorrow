## 1. Decision record

- [x] 1.1 Write ADR `docs/adr/sp-034-*.md` (proposed): GitHub App may submit PR reviews with `Pull requests: write`; amends sp-025 item 3 and sp-026 item 5; note the App's approval may not satisfy branch protection or CODEOWNERS. Link it from sp-025, sp-026 and `docs/adr/README.md`.

## 2. Persistence

- [x] 2.1 Add a Liquibase changeset (next `v1.x.xml`) creating `pull_request_approval` (project, repository id, PR number, head SHA, outcome, created at) with a unique constraint on repository, PR and head SHA.
- [x] 2.2 Add the `PullRequestApproval` entity and repository in the review module.

## 3. GitHub write

- [x] 3.1 Add `createPullRequestReview` (`POST /repos/{owner}/{repository}/pulls/{number}/reviews`) to `GitHubFeignClient`.
- [x] 3.2 Add `GitHubPullRequestReviewWriteService` using `GitHubInstallationTokenService` and `GitHubOutboundCallService`: read the PR state and head SHA, then submit an `APPROVE` review with `commit_id` and body. Map 403/404/422 to a refused result, and let transient failures propagate.

## 4. Trigger and listener

- [x] 4.1 In `RequirementDecisionMutationService.record`, for a PR source, publish `PullRequestChangesApproved` when every recomputed change summary of the PR is `APPROVED`. Approver display names come from the named summaries.
- [x] 4.2 Add a review-module `@ApplicationModuleListener` collaborator that claims the `pull_request_approval` row, skips a closed or moved PR, renders the body (changes, requirement headings, approver display names; no emails or subjects), submits, and stores the outcome.

## 5. Tests

- [x] 5.1 In `PullRequestDecisionTest` (nested `GitHubApproval`, beside the other PR-source record-decision tests), with a WireMock stub for the GitHub PR and review endpoints, cover each `SP-RV-0057` scenario: last requirement approved, PR with several changes, not all approved, already submitted for the head, PR moved, GitHub 403/422 and 5xx, approval withdrawn, baseline decision.
- [x] 5.2 Add `verification.md` mapping each scenario to its test.

## 6. Verify

- [x] 6.1 Run `openspec validate approve-pr-when-change-approved`, `./gradlew check` and `./gradlew integrationTest`.
- [ ] 6.2 Grant `Pull requests: write` on the configured GitHub App, approve a PR change end to end, and confirm the review on GitHub.
