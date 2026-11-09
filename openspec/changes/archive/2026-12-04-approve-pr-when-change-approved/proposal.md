## Why

When reviewers approve every requirement of a PR change in Specmorrow, the author still has to ask someone to approve the pull request on GitHub, repeating a decision the team already made. Posting that approval automatically closes the loop between the requirement review and the PR.

## What Changes

- When a recorded decision leaves every requirement of every change imported from an open PR approved at its saved head commit, Specmorrow submits one GitHub pull request review on that head commit with event `APPROVE`.
- The review body states that the changes were approved in Specmorrow and lists each change and requirement with the display name of the member whose decision approved it.
- The review is posted by the project's GitHub App installation, so GitHub shows the App (for example `specmorrow[bot]`) as the reviewer, not a person.
- At most one approval is posted per PR head commit. It is posted after the decision is saved, through the existing Spring Modulith event outbox; GitHub failures never fail or roll back the decision.
- No approval is posted if the PR is closed or merged, or its head on GitHub moved since the import.
- A later decision that removes approval does not dismiss the GitHub review.
- **BREAKING (operations)**: the GitHub App needs the `Pull requests: write` permission in place of read. GitHub access is no longer read-only; a new ADR amends sp-025 and sp-026.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `review`: adds `SP-RV-0057`, an approved PR change is approved on GitHub.

## Impact

- Backend: `RequirementDecisionMutationService` publishes an event; a new review-module listener and post service; `GitHubFeignClient` gains create-review; a Liquibase table records posted approvals per PR head commit.
- No OpenAPI or frontend change.
- Tests: an endpoint-level itest on the record-decision operation with a WireMock GitHub stub for the review call.
- Operations: grant `Pull requests: write` on every configured GitHub App installation before deploying.
- Docs: new ADR `sp-034` amending sp-025 (read-only access) and sp-026 (read permission, no GitHub writes).
- Depends on the unarchived change `discover-github-change-prs` (PR changes and `SP-RV-0004`); archive after it.
