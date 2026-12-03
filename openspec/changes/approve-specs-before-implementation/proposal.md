## Why

Teams that follow OpenSpec's propose-then-apply cycle want two kinds of PR on GitHub. A specification PR holds only the change proposal: the requester (product owner) approves it in Specmorrow, and it is merged. Implementation PRs then build the change and archive it.

Today the review is lost at each hand-off:
- After merge, the active change on the default branch shows every requirement as pending, because decisions are scoped to their source (sp-026 rule 3).
- The implementation PR starts pending again.
- GitHub has no signal the tech team can rely on.
- Any member can approve, including an engineer approving their own requirement edit.
- Specmorrow's `APPROVE` review (`SP-RV-0057`) lands on PRs that contain code and counts as a code review.

## What Changes

- **Outcomes follow the merge.** Once a specification PR merges, every current outcome it had shows on the active change on the default branch, with its reviewer, time and source PR. That covers approvals, rejections and change requests. The Git merge must be verified at sync and the requirement text must be unchanged. Outcomes also follow the archive move to the baseline.
- **Implementation PRs inherit.** A PR inherits the current outcomes of the default-branch snapshot its head contains, for every requirement whose text it leaves unchanged. Requirements it adds or edits do not inherit. The newest decision by time wins wherever outcomes meet.
- **Provenance is stored at sync.** Synchronization stores which merged PRs each default-branch snapshot contains, and which snapshot each open PR head is based on. Reads never run Git. When Git is unavailable, the fact stays unresolved and is retried, never treated as "not contained".
- **Only approvers approve.** Only a project approver or the change's requester may record an approval. Any member may reject or request changes. An admin designates approvers; on migration, every existing member becomes one.
- **The App approves only specification-only PRs.** It submits its approval only when every file the PR changes, including renamed paths, lies inside a change directory imported from that PR. Repositories that count the App's approval must turn on "Dismiss stale pull request approvals".
- **A requirements check, opt-in per project.** Specmorrow publishes a `Specmorrow requirements` check run on every open PR head:
  - `success` when every change requirement is approved;
  - `neutral` when the PR touches no active change;
  - `failure` when a requirement is rejected, has changes requested, or the PR cannot be read in full;
  - in progress otherwise.

  It is recomputed whenever an input changes. With the check required in branch protection, merging the specification PR means it was approved.
- **Implementation state.** On the default branch, an approved change shows "Ready for implementation", how long since merge, and which open PRs implement it. The workspace can list ready changes by age.
- **Discovery is isolated per PR.** One unreadable PR no longer fails discovery for the whole repository.
- **The default branch syncs with the PR sweep** when its head moved.
- **Scoped tokens.** Installation tokens are scoped per purpose: read-only for discovery and fetch.
- **BREAKING for single-PR teams.** A PR that mixes code and specifications no longer gets the App's approval. Migration: enable the requirements check and require it instead.
- **BREAKING (operations).** Enabling the check needs the GitHub App permission `Checks: write`. Approvers must be designated (migration assigns every existing member).

ADR: new sp-035 amends sp-026 (rule 3; manual baseline sync) and sp-034 (rule 1), and refines token scope from sp-025 and sp-029.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `review`:
  - adds `SP-RV-0063` (outcomes follow a merge to the default branch and on to the baseline), `SP-RV-0064` (a PR inherits its base snapshot's outcomes), `SP-RV-0065` (requirements check run), `SP-RV-0066` (only approvers approve), `SP-RV-0067` (derived outcomes count once in analytics) and `SP-RV-0068` (implementation state of an active change);
  - modifies `SP-RV-0057` (approve only specification-only PRs), `SP-RV-0058` (confirmation names the right GitHub effect) and `SP-RV-0062` (every outcome survives the archive move).
- `openspec`: adds `SP-O-0010` (enable the requirements check), `SP-O-0011` (provenance stored at sync), `SP-O-0012` (discovery isolates failing PRs) and `SP-O-0013` (the sweep syncs a moved default branch).
- `project`: adds `SP-P-0023` (an admin designates project approvers).

## Impact

- **Persistence (Liquibase, additive):**
  - `snapshot_merged_pull_request`: snapshot, PR, reviewed head, merge commit.
  - PR revision column `base_snapshot` with a resolution state, and column `openspec_only`.
  - `pull_request_check`: repository, head SHA, check run id, state, outcome, attempts.
  - Connection column `requirements_check`.
  - Membership column `approver`; existing members are set to true.
- **Backend:**
  - `openspec`: sync computes provenance; `PullRequestImportService` isolates failures per PR and settles closed PRs once; the sweep syncs the default branch.
  - `review`: `RequirementDecisionQueryService` derives outcomes from stored provenance; `RequirementDecisionMutationService` enforces approvers; the check listener coalesces events per PR.
  - `infra.github`: scoped tokens; `GitHubOutboundCallService` treats a 403 with `Retry-After` as a rate limit; check-run create, update and complete.
- **OpenAPI:**
  - `origin` on decision DTOs;
  - `requirementsCheck` on the connection;
  - `approver` on members;
  - implementation state and a workspace filter;
  - a new 403 on record-decision for non-approvers.
- **Frontend:**
  - check toggle, approver toggle, "Decided in PR #42 by …" labels;
  - Ready, In implementation and Cancelled states, and the Ready filter;
  - the updated `SP-RV-0058` confirmation.
- **Docs:**
  - ADR sp-035, linked from sp-025, sp-026, sp-029 and sp-034;
  - `docs/github-openspec.md`: the two-PR flow, roles, the required check, "Dismiss stale pull request approvals", `Checks: write`, and rollback;
  - a reviewer guide to single-PR versus two-PR.
- **Dependencies:** the unarchived changes `discover-github-change-prs`, `approve-pr-when-change-approved`, `confirm-pr-approval` and `reconcile-merged-pr-approvals`. Archive this change after them.
