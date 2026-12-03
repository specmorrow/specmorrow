## Context

PR changes are imported per head commit (`discover-github-change-prs`, sp-026), and their decisions are scoped to the PR.

- `RequirementDecisionQueryService.mergedApprovals` shows a merged PR's approvals on baseline requirements after archive (`SP-RV-0061`). It calls `PullRequestQueryService.mergedInto` at read time, and that runs `GitSourceCache.containsCommit` on the local, per-instance Git cache.
- `SP-RV-0062` keeps approvals through an archive move within one PR.
- `RequirementDecisionMutationService.publishWhenApproved` publishes `PullRequestChangesApproved`. `PullRequestApprovalListener` listens and submits one `APPROVE` per head (`SP-RV-0057`, sp-034).
- Discovery lists files for every open PR, but persists only PRs that touch OpenSpec files. The default branch syncs only on request (sp-026).

The first draft of this change was reviewed by a business analyst and a senior engineer. This design resolves every finding; see the table at the end.

Applicable ADRs:
- sp-004/014/018 (mutation and query services per aggregate, module boundaries)
- sp-005, sp-013 (idempotency), sp-015/019 (OpenAPI-first, identifiers)
- sp-016/020/021 (additive Liquibase), sp-022
- sp-025/026/029 (GitHub credentials, PR provenance, Git cache)
- sp-027/030/031/033 (admin role, imports, baseline decisions, carry-forward), sp-032, sp-034

New sp-035.

## Goals / Non-Goals

**Goals:**
- keep every outcome through merge and into implementation PRs, on identical text only;
- a merge gate that is correct on every instance and never flips on an infrastructure error;
- approval by accountable people only;
- the App approves specification text only;
- the business can see what is ready and what is being built.

**Non-Goals:**
- enforcing a two-PR flow;
- inheriting from another open PR (stacked PRs);
- webhooks;
- notifying people (teams use GitHub Actions on the merge, which the required check makes meaningful);
- mapping GitHub users to members, so self-approval by a PR author who is also an approver is not detected;
- per-requirement approver lists;
- quorum or four-eyes rules beyond "any member can block".

## Decisions

### 1. Provenance is a stored fact, written at sync (`SP-O-0011`)

**Default-branch sync.** Default-branch sync calls `mergedInto` on the instance that just fetched. It stores rows in `snapshot_merged_pull_request (snapshot_id, pr_number, reviewed_head_sha, merge_commit_sha)`, one per merged PR whose merge commit the snapshot contains.

**PR heads.** PR sync and default-branch sync store `base_snapshot_id` with `base_state ∈ {RESOLVED, NONE, UNRESOLVED}` on each open PR revision. Resolution:
1. `M = git merge-base H D`, where `H` is the head and `D` is the newest snapshot's source commit.
2. Walk `git rev-list M` in a single process. Stop at the first commit that is a saved snapshot's source commit for the same `repositoryId`.

The walk has no fixed cap. It stops at the first hit, and in practice that is the PR's branch point.

**Failure handling.**
- A Git failure, a lock timeout or a missing object sets `UNRESOLVED`. The sync then throws `GitHubTransientException` for that PR only, so the next sweep retries it.
- `NONE` means the walk finished without a hit, and only that.
- `containsMerge` stops mapping exceptions to `false`. It now propagates them.

**Rules.**
- Reads use only stored rows. No Git runs in reads, listeners or decision-write transactions.
- The Caffeine cache is not used for any of this. That also sidesteps the `anonymous-<uuid>` keys that `UserKeyGenerator` gives system callers.
- Alternative, computing at read time: rejected. It is per instance, slow under the repository lock, and it ran inside the decision transaction.

### 2. One rule for outcomes that cross sources (`SP-RV-0063`, `SP-RV-0064`, `SP-RV-0062` modified)

**Candidates.** For a requirement anchor (path, heading, operation, content hash) on a source, the candidates are:
- the source's own decisions;
- decisions on PRs recorded in `snapshot_merged_pull_request` for this snapshot, when the source is the default branch;
- decisions on the base snapshot's default-branch source, own and merged (applied recursively), when the source is a PR;
- the same anchor before an archive move in the same PR, or from the active change after archive (`SP-RV-0061`).

All outcomes cross: APPROVED, REJECTED and CHANGES_REQUESTED.

**Winner.** The effective outcome is the candidate with the newest `decided_at`, with ties broken by decision id. This matches reconcile-merged-pr-approvals ("later decisions take precedence") and replaces `putIfAbsent`.

**Origin.** Each derived outcome carries `origin {source: PR|DEFAULT_BRANCH, number?, commit}`. The API calls it "derived". The word "carried" is avoided because sp-033 uses `carriedForward`. The UI label is "Decided in PR #42 by <name>, <date>".

**History.** `RequirementDecisionQueryService` lists derived decisions with their origin, so a superseded derived approval stays visible.

**Effect on `SP-RV-0057`.** Derived approvals count toward it. The review body names each requirement's approver and origin.

### 3. Approvers (`SP-P-0023`, `SP-RV-0066`)

**Who.** Membership gains `approver boolean`. The Liquibase migration sets it to `true` for existing members, which keeps today's behaviour. New members default to `false`. Only a caller with `ADMIN` can change it, as with membership itself (`SP-P-0003`).

**Enforcement.** `RequirementDecisionMutationService` rejects `APPROVED` from a caller who is neither an approver nor the change's requester (`SP-RV-0052`) with 403 `problem` "approver-required". REJECTED and CHANGES_REQUESTED stay open to every member. The rule is checked when the decision is recorded. Removing an approver later does not change past decisions.

**Scope.** Decision import (sp-030) and carry-forward (sp-033) are administrator actions that keep their original attribution; they are unchanged. The design-system decision controls hide "Approve" for non-approvers.

### 4. The App's approval only for specification-only heads (`SP-RV-0057` modified, `SP-RV-0058` modified)

**Gate.** Discovery stores `openspec_only` on each revision: true when every `filename` and every `previous_filename` of the PR files list lies inside a change directory imported from that PR. A truncated list (GitHub stops at 3,000 files) is false. A missing value, on revisions saved before this change, is false until the next head.

**Event.** `publishWhenApproved` in `RequirementDecisionMutationService` publishes `PullRequestChangesApproved` only when `openspec_only` is true. `SP-RV-0058` says "will approve the pull request on GitHub" only in that case. Otherwise it says the requirements check will pass, or nothing when the check is off.

**Docs.** `docs/github-openspec.md` makes "Dismiss stale pull request approvals when new commits are pushed" a requirement for repositories that count the App's approval. Whether an App's review counts toward required approvals depends on repository rules; verify it against GitHub's documentation in task 8.1.

### 5. The requirements check (`SP-RV-0065`, `SP-O-0010`)

**Trigger.** Event `RequirementsCheckDue(project, repositoryId, scope)`, where `scope` is one PR or every open PR. It is published after commit by:
- PR sync, for heads with no check row;
- default-branch sync, for every open PR;
- a decision on a PR, for that PR;
- a decision on the default-branch source, for every open PR;
- a requester or approver change, for every open PR;
- enabling the check, for every open PR.

**Listener.**
- It computes the state when the event is delivered, from stored facts.
- It coalesces per (repository, head SHA): one row in `pull_request_check`, unique on repository and head SHA.
- It skips the call when the computed state equals the published one.
- Several open PRs on one head SHA publish their least-passing state.

**States.**

| Condition | Check run |
| --- | --- |
| The PR touches no active change directory | `completed` / `neutral`, "No requirement changes" |
| Every change requirement's effective outcome is APPROVED | `completed` / `success`, "N of N requirements approved" |
| Any REJECTED or CHANGES_REQUESTED | `completed` / `failure`, with counts per outcome |
| File list truncated, or the PR failed discovery | `completed` / `failure`, "Specmorrow could not read this PR in full" |
| `base_state = UNRESOLVED` and no published state | `queued`, "Waiting for Git history" |
| Otherwise | `in_progress`, "M of N requirements approved" |

- "Change requirements" are the requirements of the active changes whose directories the PR touches.
- An `UNRESOLVED` base never replaces a published state.
- A published `success` is replaced only by a state computed from stored facts.

**Output.** The output holds counts and change names only, never reviewer names, emails or ids. `details_url` links to the PR source in Specmorrow.

**Failures.**
- Transient errors (5xx, 429, and 403 with `Retry-After` or `X-RateLimit-Remaining: 0`) are retried by the outbox.
- 403, 404 and 422 mark the row `REFUSED`. The next sync retries `REFUSED` rows at most once per sweep, so a permission granted later starts working without manual action.
- When GitHub reports a run as stale, the next update creates a new run.

**Disabling.** Disabling the check, or the rollback task, completes every non-completed run as `neutral`, "Specmorrow check disabled", so required checks do not block forever.

**Defaults.** The check is opt-in per project and off by default.

### 6. Discovery robustness (`SP-O-0012`, `SP-O-0013`)

**Isolation.** Each PR is imported in its own try block. A PR that is too large, whose head moved, or that fails validation gets an error state and a `failure` check; the others publish. This removes the all-or-nothing `InvalidOpenSpecImportException` path for single PRs. Enumeration failures still fail the sync.

**Code-only heads.** These are recorded only in `pull_request_check`, never in the collection payload.

**Closed PRs.** These are settled once: their final state is saved and they leave the per-sync `getPullRequest` re-check.

**Default branch.** The sweep reads the default branch's head SHA (one call) and syncs it when it differs from the newest snapshot. This amends sp-026's "baseline synchronization remains manual".

### 7. Scoped tokens

`GitHubInstallationTokenService` requests tokens with explicit `permissions` and `repository_ids`:

| Purpose | Permissions |
| --- | --- |
| Discovery and Git fetch | `contents: read`, `pull_requests: read` |
| Review submission | `pull_requests: write` |
| Check runs | `checks: write` |

Tokens are cached per (installation, purpose, repository).

### 8. Implementation state (`SP-RV-0068`)

Derived on the default branch, per active change:

| State | When |
| --- | --- |
| `READY` | Every requirement's effective outcome is APPROVED. Shows the time since its merge (the `merge_commit` time from `snapshot_merged_pull_request`, else the newest approval) |
| `IN_IMPLEMENTATION` | `READY`, and an open PR touches the change directory. Lists those PR numbers |
| `CANCELLED` | Any requirement is REJECTED on the default branch, or a merged PR deleted the change directory without archiving it. Kept in history |

The workspace gains a "Ready for implementation" filter, sorted by age.

### 9. Analytics (`SP-RV-0067`)

Analytics read only each decision's own source. Derived outcomes add no instances, counts or reviewer credit.

## Risks / Trade-offs

- **A required check during an outage.** Merges wait. A repository admin can bypass. The check is opt-in.
- **Up to 15 minutes from a push to the check.** Manual refresh remains available.
- **Stored provenance** adds two tables and columns, with no backfill. Existing PRs resolve on their next sync.
- **Approver migration grants everyone.** Teams must narrow the list deliberately. The release notes say so.
- **Breaking for single-PR teams.** Migration: enable and require the check.
- **Behaviour taken from memory, to verify against GitHub's docs before implementation (task 8.1):**
  - check runs on fork PR heads;
  - `neutral` satisfying a required check;
  - the 14-day stale rule;
  - whether an App's approval counts toward required reviews.

## Migration Plan

1. Accept sp-035. Grant `Checks: write` where the check will be enabled, and have installations accept it.
2. Deploy the additive Liquibase changes. `approver` is set to true for existing members. No other backfill.
3. Per project: narrow the approvers, enable the check, then require `Specmorrow requirements` in branch protection, with "Dismiss stale pull request approvals" turned on.
4. Rollback:
   1. Disable the check on every project, which completes open runs as `neutral`.
   2. Remove the required check from branch protection.
   3. Redeploy. Tables and columns stay (sp-021).

## Review findings and their resolution

| Finding | Resolution |
| --- | --- |
| BA 1 stale check | Decision 5 triggers; Decision 1 resolves the base at every sync |
| BA 2 no go signal | Required check plus roles in `docs/github-openspec.md`; `SP-RV-0065` scenario "Spec PR cannot merge unapproved" |
| BA 3 single-PR claim false | Marked BREAKING; migration step 3 |
| BA 4 anyone approves | Decision 3, `SP-RV-0066`, `SP-P-0023` (option A) |
| BA 5 rejections vanish | Decision 2: all outcomes cross |
| BA 6 20-snapshot cap | Decision 1: merge-base walk, no cap |
| BA 7 no post-approval states | Decision 8, `SP-RV-0068` |
| BA 8 green check misread | `neutral` "No requirement changes"; "change requirements" defined |
| BA 9 analytics double count | Decision 9, `SP-RV-0067` |
| BA 10 wording | Testable wording in the specs, one term ("default branch"), one label, reviewer guide (task 7.2) |
| Eng 1 per-instance ancestry | Decision 1: stored facts; `UNRESOLVED` never downgrades |
| Eng 2 missing triggers | Decision 5 trigger list; `SP-O-0013` scheduled default-branch sync |
| Eng 3 code-only rate cost and all-or-nothing | Decision 6 |
| Eng 4 refusal blocks forever | Decision 5 failures: retry `REFUSED`, 403 + `Retry-After` is transient, coalescing |
| Eng 5 precedence loses re-approval | Decision 2: newest by time; active-change outcomes to baseline |
| Eng 6 approval vs outcome mismatch | Decision 2: all outcomes, one rule in ADR, design and spec; derived approvals and `SP-RV-0057` |
| Eng 7 spec-only gate | Decision 4: inside imported change directories, renames, unknown = false, correct class |
| Eng 8 read cost | Decision 1: no Git at read or in write transactions |
| Eng 9 App approval vs code review | Decision 4: require "Dismiss stale…"; ADR wording softened; verify in task 8.1 |
| Eng 10 stuck runs | Decision 5: disable and rollback complete runs `neutral`; stale runs recreated |
| Eng 11 unscoped tokens | Decision 7 |
| Eng 12 spec quality | History of derived outcomes (Decision 2); "SHALL NOT inherit"; no "carried"; `repositoryId`; added scenarios; `SP-RV-0058` modified |
