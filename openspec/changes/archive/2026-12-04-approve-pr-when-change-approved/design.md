## Context

PR changes are imported per PR head commit (`discover-github-change-prs`, sp-026) and reviewed with decisions scoped to the PR (`SP-RV-0004`). `RequirementDecisionMutationService.record` saves a decision and recomputes the change summary; the summary status is `APPROVED` when every requirement of the change is approved. GitHub access today is read-only: sp-025 says so, and sp-026 grants `Pull requests: read` and lists GitHub review submission as a non-goal. Spring Modulith's JPA event publication registry (`event_publication`) and `OutboxResubmitService` exist, but no module listener uses them yet.

Applicable ADRs: sp-001/003/008 (itest structure, named request helpers, fixtures), sp-004/014/018 (mutation and query services per aggregate, module boundaries, Spring conventions), sp-005 (comments state invariants), sp-016/020/021 (additive Liquibase), sp-017/025/026 (installation-token credentials, GitHub access), sp-024 (explicit types), sp-032 (display names from Keycloak). New sp-034 amends sp-025 and sp-026.

## Goals / Non-Goals

**Goals:** submit one GitHub `APPROVE` review per PR head commit when every requirement of every change in that PR is approved; never let GitHub affect the saved decision.

**Non-Goals:** reviews as an individual GitHub user (needs per-user OAuth tokens); dismissing a review when approval is withdrawn; posting on a new head commit whose unchanged requirements keep their approvals (no decision is recorded, so nothing triggers); merging; a UI or API for approval status; per-project opt-in; triggering from decision imports or baseline decisions.

## Decisions

### Post as the GitHub App, name the approvers in the body

The installation token can only act as the App. The body lists change, requirement heading and approver display name so the PR shows who decided. Alternative, user-to-server OAuth per reviewer: rejected for now: token storage, consent and refresh for one feature. Display names are already shown to project members; emails and subjects never leave Specmorrow.

### Trigger from the decision write, deliver through the event outbox

After saving a PR decision, `record` checks the recomputed summaries for the PR. If every change is `APPROVED`, it publishes `PullRequestChangesApproved` (project, repository id, PR number, head SHA, and per change the requirement headings with approver display names) inside the decision transaction. A review-module `@ApplicationModuleListener` handles it after commit in its own transaction. The registry keeps the publication incomplete when the listener throws, and `OutboxResubmitService` retries it with its existing backoff. Alternative, call GitHub inside `record`: rejected, it couples the decision response and transaction to GitHub latency and failures.

### One approval per head commit, claimed before the call

The listener inserts a `pull_request_approval` row (project, repository id, PR number, head SHA, outcome, created at; unique on repository, PR, head SHA) and flushes before calling GitHub. A concurrent listener for the same head blocks on the unique index and then skips on the constraint violation. The row commits only with the listener transaction, so a transient failure rolls it back and the retry claims again. Outcomes: `SUBMITTED`, `SKIPPED` (PR closed or head moved), `REFUSED` (403, 404, 422).

### Recheck GitHub before submitting

The listener reads the PR (`getPullRequest`, already in `GitHubFeignClient`). It skips when the state is not `open` or `head.sha` differs from the event's head SHA. It then calls `POST /repos/{owner}/{repo}/pulls/{number}/reviews` with `commit_id`, `event: APPROVE` and the body. Calls go through `GitHubOutboundCallService` and `GitHubInstallationTokenService`, so retry, concurrency and rate-limit handling stay as today. A new `GitHubPullRequestReviewWriteService` in `infra.configuration.github` sits beside `GitHubRepositoryReadService`. The review module reaches it through `PullRequestApprovalSubmitService` in `openspec.service` (the module's named interface), which finds the project's active binding for the repository. A disconnected or replaced binding counts as skipped.

### Failure classification

`GitHubTransientException` (5xx, 429, rate limit) propagates, so the publication stays incomplete and is retried. 403, 404 and 422 mean the review can never be submitted (missing permission, PR gone, PR closed): record `REFUSED`, log a warning with repository and PR number, and complete the publication.

## Risks / Trade-offs

- [Crash after GitHub accepts the review, before commit] → the retry submits a second identical approval. Rare, and harmless for merging. Accepted.
- [The App's approval may not satisfy branch protection or CODEOWNERS] → required-review counting depends on repository rules. Document in sp-034; Specmorrow does not change repository settings.
- [The DB transaction stays open during two GitHub calls] → bounded by Feign timeouts, and the event is rare.
- [Approval withdrawn between publish and delivery] → the listener uses the event's content, so it can still approve. The window is milliseconds after commit, and dismissal is a non-goal.
- [Missing write permission after deploy] → every all-approved PR logs one `REFUSED`; decisions are unaffected. Grant the permission before deploying.

## Migration Plan

1. Accept sp-034; grant `Pull requests: write` on each configured GitHub App and approve the installation updates.
2. Deploy: additive Liquibase changeset for `pull_request_approval`. No backfill: PRs that are already fully approved get a review only on their next recorded decision.
3. Rollback: redeploy the previous version. The table stays (sp-021). Submitted reviews stay on GitHub.

## Open Questions

- Should a new head commit whose requirements all keep their approvals get a fresh approval from PR sync? Left out until requested.
