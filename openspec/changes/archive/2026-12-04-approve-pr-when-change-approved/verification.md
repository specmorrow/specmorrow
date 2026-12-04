# Verification: approve-pr-when-change-approved

Endpoint-level tests are in `src/itest/java/com/specmorrow/openspec/PullRequestDecisionTest.java`, nested class `GitHubApproval` ("recordRequirementDecision approves a fully approved PR on GitHub"). They call the record-decision endpoint, stub GitHub with WireMock, wait until every Spring Modulith event publication has completed, and then check the GitHub requests and the `pull_request_approval` row.

| `SP-RV-0057` scenario | Test |
|---|---|
| Last requirement approved | `approvesWhenLastRequirementApproved` |
| PR with several changes | `approvesAfterEveryChange` |
| Not every requirement approved | `waitsForEveryRequirement` |
| Approval already submitted for the head commit | `approvesHeadOnce` |
| PR moved on GitHub | `skipsMovedPr` (closed, moved) |
| GitHub refuses or fails | `recordsRefusal` (403, 422), `retriesTransientFailure` (503, then resubmitted) |
| Approval later withdrawn | `keepsReviewWhenWithdrawn` |
| Baseline decision | `ignoresBaselineDecisions` |

## Runs (2026-11-09)

- `openspec validate approve-pr-when-change-approved`: valid.
- `./gradlew check -x integrationTest`: passed (unit tests, checkstyle, Modulith verification, OpenAPI itest coverage).
- `./gradlew integrationTest`: 209 tests, 0 failures. An earlier full run had one failure in `PullRequestSchedulingTest.competingNodeSkips` at 20:45:25. That was within a minute of the `0 */15` discovery cron, which holds `github-change-pr-discovery` for at least a minute. The test passed alone and in the next full run.
- Not yet done: task 6.2, the end-to-end check against real GitHub.
