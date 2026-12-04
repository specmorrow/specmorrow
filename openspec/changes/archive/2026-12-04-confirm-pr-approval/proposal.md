## Why

Since `SP-RV-0057`, the decision that approves the last requirement of a PR makes Specmorrow approve that PR on GitHub, but nothing in Specmorrow tells the reviewer. The approval is sent after the decision is saved and can be skipped or refused, so reviewers can't tell whether GitHub was updated without opening the PR.

## What Changes

- When a member's decision on a PR source leaves every requirement of every change in that PR approved, the reviewer sees a non-blocking confirmation saying Specmorrow will approve PR #N on GitHub. It offers a "Back to changes" action and a dismiss button. The page does not redirect automatically.
- The confirmation appears only for the member whose decision completed the approval, and only on PR sources. Baseline decisions, decisions that leave any requirement unapproved, and decisions on a PR that was already fully approved show no confirmation.
- A PR change page shows the GitHub approval status for its saved head commit: sending, approved on GitHub, not sent (PR closed, merged or moved), or refused by GitHub.
- A new read-only API operation returns that status for one PR source.
- The design-system alert gains a non-interrupting `success` tone.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `review`: adds `SP-RV-0058`, the reviewer is told when their decision approves a PR, and `SP-RV-0059`, a PR change shows its GitHub approval status.

## Impact

- Backend: a new review-module read operation over `pull_request_approval` and the PR's current decisions. No schema change.
- OpenAPI: a new `GET` operation for a PR source's approval status, with its DTO. An integration-test class of the same name is required (`./gradlew check`).
- Frontend: `project-overview` shows the confirmation after `recordDecision` and the status on a PR change page. `ds-alert` gets `tone="success"`.
- Tests: an endpoint itest for the new operation and frontend specs for the confirmation and status.
- Depends on the unarchived change `approve-pr-when-change-approved` (`SP-RV-0057`, table `pull_request_approval`). Archive this change after it.
