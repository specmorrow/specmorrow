---
sidebar_label: Review
---

## ADDED Requirements

### Requirement: `SP-RV-0063` Outcomes follow a merged PR to the default branch and the baseline

When synchronization has recorded that a default-branch snapshot contains a PR's merge commit (`SP-O-0011`), each current outcome of that PR (APPROVED, REJECTED or CHANGES_REQUESTED) SHALL apply to the same requirement of the same active change in that snapshot, when the snapshot's requirement has the same heading, operation and content hash. After a later archive moves that active change into the baseline with unchanged text, its effective outcome SHALL apply to the resulting baseline requirement, as `SP-RV-0061` does for PR approvals. For each requirement, the decision with the newest decision time among the source's own decisions and the applied decisions SHALL be its current outcome. An applied decision SHALL keep its reviewer, decision time and origin (source PR or default branch). It SHALL appear in the requirement's decision history, and it SHALL NOT create a decision or audit event. Matching path and content alone SHALL NOT apply a decision.

#### Scenario: Approved specification PR merges
- **WHEN** every requirement of change `add-profile` is approved in PR 42, PR 42 merges, and the default branch is synchronized
- **THEN** each requirement of `add-profile` on the default branch has current outcome APPROVED with its reviewer, time and origin PR 42
- **AND** the change summary status is APPROVED with 0 pending and no new decision event

#### Scenario: PR merged with a change requested
- **WHEN** PR 42 merges while one requirement has CHANGES_REQUESTED and the others are approved
- **THEN** on the default branch that requirement is CHANGES_REQUESTED with origin PR 42, and the others are APPROVED

#### Scenario: Requirement edited on the default branch after merge
- **WHEN** a later default-branch commit changes the text of one approved requirement of `add-profile`
- **THEN** that requirement has no current outcome, and the other requirements keep their outcomes from PR 42

#### Scenario: Later decision on the default branch
- **WHEN** after PR 42 merged, a member requests a change on one of its approved requirements on the default branch
- **THEN** the member's decision is the current outcome, and the approval from PR 42 stays in the requirement's history

#### Scenario: Re-approval in a later PR wins
- **WHEN** a requirement is CHANGES_REQUESTED on the default branch, PR 43 changes nothing in it, an approver approves it in PR 43, and PR 43 merges
- **THEN** the requirement's current outcome on the default branch is the newer approval from PR 43

#### Scenario: Archive carries the outcome to the baseline
- **WHEN** a later commit archives `add-profile` with unchanged requirement text
- **THEN** each resulting baseline requirement shows the outcome and origin it had on the active change

#### Scenario: PR closed without merge
- **WHEN** PR 42 is closed without merging
- **THEN** no decision of PR 42 applies on the default branch

#### Scenario: Merge not yet verified
- **WHEN** the default branch was synchronized but Git history could not be read, so the merge is unresolved
- **THEN** no decision of PR 42 applies yet, and it applies after the next synchronization resolves the merge

### Requirement: `SP-RV-0064` A PR inherits the outcomes of its base snapshot

For a PR head whose base snapshot is recorded (`SP-O-0011`), each requirement of an active change in the PR SHALL take, as an applied decision, the current outcome that the same path, heading, operation and content hash has now on the base snapshot's default-branch source, including outcomes applied there (`SP-RV-0063`). The rules of `SP-RV-0063` for newest decision, origin, history and events SHALL apply. A requirement that the PR adds, or whose text it changes, SHALL NOT inherit. Changes to files other than delta specs SHALL NOT affect inheritance. When the PR head has no recorded base snapshot, or its base is unresolved, the PR SHALL NOT inherit.

#### Scenario: Implementation PR leaves the specification unchanged
- **WHEN** PR 50 branches from a default-branch commit where every requirement of `add-profile` is APPROVED, changes code and `tasks.md`, and archives `add-profile` without changing its requirements
- **THEN** every requirement of `add-profile` in PR 50 is APPROVED with origin "default branch" and its original reviewer
- **AND** PR 50's summary has 0 pending and no new decision event

#### Scenario: Implementation PR edits a requirement
- **WHEN** PR 50 changes the text of one approved requirement of `add-profile`
- **THEN** that requirement has no current outcome in PR 50, and the other requirements keep their inherited outcomes

#### Scenario: Branched before the specification merged
- **WHEN** PR 50's base snapshot does not contain the merge of the specification PR
- **THEN** PR 50 inherits only what its base snapshot holds, and inherits more after it merges the default branch and is synchronized

#### Scenario: Long-lived branch
- **WHEN** PR 50 branched three months and hundreds of snapshots ago from a commit where `add-profile` was approved
- **THEN** PR 50 still inherits from that base snapshot

#### Scenario: Unrelated PR with identical text
- **WHEN** PR 60 contains a change with the same path and text as an approved change, but its base snapshot does not contain that change
- **THEN** PR 60 inherits nothing for it

#### Scenario: Decision on the PR
- **WHEN** a member rejects an inherited requirement in PR 50
- **THEN** the rejection is the requirement's current outcome in PR 50, and the default branch is unaffected

### Requirement: `SP-RV-0065` Open PRs carry a requirements check

When the project's requirements check is enabled (`SP-O-0010`), the system SHALL keep one GitHub check run named `Specmorrow requirements` on the head commit of each open PR of the connected repository, using the project's GitHub App installation. "Change requirements" are the requirements of the active changes whose directories the PR touches. The check run SHALL be:
- `neutral` with "No requirement changes" when the PR touches no active change;
- `success` when every change requirement's current outcome is APPROVED, including applied outcomes (`SP-RV-0064`);
- `failure` when any change requirement is REJECTED or has CHANGES_REQUESTED, or when the system could not read the PR in full;
- in progress otherwise.

The system SHALL recompute the check run after each synchronization of the PR or of the default branch, after each decision on the PR or on the default branch, after a change of approvers or requester, and when the check is enabled. It SHALL update GitHub only when the result changes. When Git history is unresolved, it SHALL NOT replace a published result. The check run SHALL state counts per outcome and the change names, link to the PR in Specmorrow, and SHALL NOT contain reviewer names, email addresses, subjects or database identifiers. Publishing SHALL happen after the triggering write is saved, and a GitHub failure SHALL NOT fail or roll back it. Transient failures SHALL be retried. A refused request SHALL be retried at the next synchronization.

#### Scenario: Specification PR under review
- **WHEN** PR 42 changes only `openspec/changes/add-profile/` and two of its three requirements are approved
- **THEN** its check run is in progress and reports 2 of 3 requirements approved

#### Scenario: Specification PR cannot merge unapproved
- **WHEN** branch protection requires `Specmorrow requirements` and PR 42 has a pending requirement
- **THEN** the check run is not `success`, so GitHub blocks the merge

#### Scenario: Last requirement approved
- **WHEN** an approver approves the last pending requirement of PR 42
- **THEN** the check run on PR 42's head commit completes with `success`

#### Scenario: Change requested
- **WHEN** a member requests a change on a requirement of PR 42
- **THEN** the check run completes with `failure`

#### Scenario: Code-only PR
- **WHEN** PR 70 touches no active change directory
- **THEN** its check run completes `neutral` with "No requirement changes"

#### Scenario: Decision on the default branch changes an open PR
- **WHEN** PR 50 inherits approvals for `add-profile`, and a member requests a change on one of them on the default branch
- **THEN** PR 50's check run is updated to `failure` without a new push

#### Scenario: Base snapshot recorded after the PR was opened
- **WHEN** PR 50 was opened before the default-branch commit it contains was synchronized
- **THEN** after that synchronization PR 50's check run reflects the inherited outcomes without a new push

#### Scenario: PR that cannot be read in full
- **WHEN** PR 80 changes more files than GitHub lists, or fails discovery
- **THEN** its check run completes with `failure` and says Specmorrow could not read the PR in full, and other PRs are unaffected

#### Scenario: Git history unavailable
- **WHEN** a published check run is `success` and the next synchronization cannot read Git history for PR 42
- **THEN** the check run stays `success` until the history is read

#### Scenario: Check enabled with open PRs
- **WHEN** an owner enables the check while PRs 42 and 70 are open
- **THEN** both get a check run without a new push

#### Scenario: GitHub refuses, then permission is granted
- **WHEN** GitHub refuses the check run because the installation lacks `Checks: write`, and the permission is granted later
- **THEN** the next synchronization publishes the check run

### Requirement: `SP-RV-0066` Only approvers can approve

The system SHALL accept an APPROVED decision (`SP-RV-0002`) only from a project approver (`SP-P-0023`) or from the change's requester (`SP-RV-0052`). Other members SHALL receive 403 and nothing SHALL be stored. Every member MAY record REJECTED or CHANGES_REQUESTED. The decision controls SHALL NOT offer approval to members who cannot approve. Decision import (sp-030) and carry-forward (sp-033) SHALL be unaffected. Removing an approver SHALL NOT change decisions already recorded.

#### Scenario: Approver approves
- **WHEN** a project approver approves a requirement
- **THEN** the decision is saved

#### Scenario: Requester approves
- **WHEN** the requester of change `add-profile`, who is not a project approver, approves one of its requirements
- **THEN** the decision is saved

#### Scenario: Member who is not an approver
- **WHEN** a member who is neither an approver nor the requester approves a requirement
- **THEN** 403 is returned, nothing is stored, and the member can still request a change

#### Scenario: Engineer edits and tries to approve
- **WHEN** an engineer who is not an approver edits a requirement in PR 50 and tries to approve it
- **THEN** 403 is returned, and the requirement stays without an outcome until an approver decides

### Requirement: `SP-RV-0067` Analytics count a decision once

Analytics (`SP-RV-0011` to `SP-RV-0014`) SHALL count each decision only on the source where it was recorded. Decisions applied to another source (`SP-RV-0063`, `SP-RV-0064`) SHALL NOT add requirement instances, outcome counts or reviewer credit.

#### Scenario: Approval inherited by two PRs
- **WHEN** an approver approves a requirement in PR 42, PR 42 merges, and PRs 50 and 51 inherit the approval
- **THEN** the reviewer breakdown credits that approver once, and the inherited approvals add no counts

### Requirement: `SP-RV-0068` Active changes show their implementation state

On the default branch, each active change SHALL show one implementation state:
- `READY`: every requirement's current outcome is APPROVED.
- `IN_IMPLEMENTATION`: the change is `READY`, and at least one open PR touches its directory.
- `CANCELLED`: any requirement is REJECTED, or a merged PR deleted the change directory without archiving it.

A `READY` or `IN_IMPLEMENTATION` change SHALL show how long ago it became approved: the time of its merge, or of its newest approval if it was approved on the default branch. An `IN_IMPLEMENTATION` change SHALL list the open PRs that touch it. The workspace SHALL let members list `READY` changes, oldest first. A cancelled change SHALL remain readable in history.

#### Scenario: Ready after merge
- **WHEN** PR 42 with change `add-profile`, fully approved, merged three days ago
- **THEN** `add-profile` is `READY`, approved 3 days ago, and appears in the ready list

#### Scenario: Implementation started
- **WHEN** PR 50 opens and changes `openspec/changes/add-profile/tasks.md`
- **THEN** `add-profile` is `IN_IMPLEMENTATION` and lists PR 50

#### Scenario: Cancelled
- **WHEN** an approver rejects a requirement of `add-profile` on the default branch
- **THEN** `add-profile` is `CANCELLED` and leaves the ready list

## MODIFIED Requirements

### Requirement: `SP-RV-0057` An approved PR change is approved on GitHub

When a member records a decision (`SP-RV-0002`) on a PR source and, after it is saved, every requirement of every change imported from that PR at its saved head commit has current outcome APPROVED, including applied outcomes (`SP-RV-0064`), the system SHALL submit one GitHub pull request review with event `APPROVE` on that head commit, using the project's GitHub App installation, provided the head is specification-only. A head is specification-only when every changed file, and the previous path of every renamed file, lies inside a change directory imported from that PR. A head whose changed files cannot all be listed, or that was saved before this was recorded, SHALL NOT count as specification-only. The review body SHALL say the changes were approved in Specmorrow and list each change and requirement with the display name of the member whose current decision approved it and, for an applied decision, its origin; it SHALL NOT contain email addresses, subjects or database identifiers. The system SHALL submit at most one approval per repository, PR and head commit. It SHALL submit after the decision is saved; a GitHub failure SHALL NOT fail or roll back the decision. Transient GitHub failures SHALL be retried; a refused review (missing permission, closed PR) SHALL NOT be retried. Before submitting, the system SHALL skip the approval when the PR is no longer open on GitHub or its head commit differs from the saved head commit. A later decision that leaves a requirement not approved SHALL NOT dismiss a submitted review. Decision imports and baseline decisions SHALL NOT submit a review.

#### Scenario: Last requirement approved
- **WHEN** PR 42 at head `abc123` changes only `openspec/changes/add-profile/`, imports change `add-profile` with three requirements, two are approved, and an approver approves the third
- **THEN** the decision is saved and returned as before
- **AND** one GitHub review with event `APPROVE` and commit `abc123` is submitted on PR 42, naming `add-profile`, its three requirements and the member who approved each

#### Scenario: PR also changes code
- **WHEN** PR 50 changes code and `openspec/changes/add-profile/`, and an approver approves its last pending requirement
- **THEN** no GitHub review is submitted

#### Scenario: PR edits the baseline directly
- **WHEN** PR 44 changes `openspec/changes/add-export/` and `openspec/specs/export/spec.md`
- **THEN** no GitHub review is submitted

#### Scenario: Inherited approvals complete the PR
- **WHEN** PR 45 changes only `openspec/changes/add-profile/tasks.md`, inherits approval for every requirement, and an approver records an approval on one of them
- **THEN** one review is submitted, naming the origin of each inherited approval

#### Scenario: PR with several changes
- **WHEN** PR 42 imports changes `add-profile` and `add-export`, and every requirement of `add-profile` but not of `add-export` is approved
- **THEN** no GitHub review is submitted
- **AND** when the last requirement of `add-export` is approved, one review lists both changes

#### Scenario: Not every requirement approved
- **WHEN** a decision leaves a requirement of the PR pending, rejected or with changes requested
- **THEN** no GitHub review is submitted

#### Scenario: Approval already submitted for the head commit
- **WHEN** an approver records another approval on PR 42 after an approval was submitted for head `abc123`
- **THEN** no second review is submitted for `abc123`

#### Scenario: PR moved on GitHub
- **WHEN** every requirement is approved at saved head `abc123`, but GitHub reports PR 42 closed, merged or at a different head commit
- **THEN** no review is submitted, and the decision stays saved

#### Scenario: GitHub refuses or fails
- **WHEN** GitHub answers the review request with 403 or 422, or with 5xx or a rate limit
- **THEN** the decision stays saved; a refusal is logged without retry, and a transient failure is retried later

#### Scenario: Approval later withdrawn
- **WHEN** after a review was submitted a member requests a change on a requirement of PR 42
- **THEN** the GitHub review is not dismissed

#### Scenario: Baseline decision
- **WHEN** every requirement of a baseline spec is approved
- **THEN** no GitHub review is submitted

### Requirement: `SP-RV-0058` The reviewer is told when their decision approves a PR

When a member's decision (`SP-RV-0002`) on a PR source is saved and, after it, every requirement of every change imported from that PR at its saved head commit has current outcome APPROVED, while before it at least one did not, the page SHALL show that member a non-blocking confirmation. The confirmation SHALL name the PR number and the GitHub effect that follows: that Specmorrow will approve the PR on GitHub when its head is specification-only (`SP-RV-0057`); otherwise that the `Specmorrow requirements` check will pass when the check is enabled (`SP-RV-0065`); otherwise no GitHub effect. It SHALL offer an action that opens the project's Changes section and a control that dismisses it. The page SHALL NOT open another view or move focus on its own, and the confirmation SHALL be announced politely, never as an alert. No confirmation SHALL be shown for baseline decisions, for a decision after which any requirement of the PR is not approved, for a decision on a PR that was already fully approved, or to other members.

#### Scenario: Last requirement of a specification-only PR approved
- **WHEN** PR 42 changes only change directories, every requirement but one is approved, and an approver approves the last one
- **THEN** that member stays on the requirement and sees "All requirements of PR #42 are approved. Specmorrow will approve the pull request on GitHub."
- **AND** the confirmation offers "Back to changes" and a dismiss control

#### Scenario: Last requirement of a PR that also changes code
- **WHEN** PR 50 also changes code, the requirements check is enabled, and an approver approves its last pending requirement
- **THEN** the member sees "All requirements of PR #50 are approved. The Specmorrow requirements check will pass."

#### Scenario: Back to changes
- **WHEN** the member chooses "Back to changes" on the confirmation
- **THEN** the project's Changes section opens and the confirmation is gone

#### Scenario: PR not yet fully approved
- **WHEN** an approver approves a requirement and another requirement of the PR is still pending, rejected or has changes requested
- **THEN** no confirmation is shown

#### Scenario: PR already fully approved
- **WHEN** every requirement of PR 42 is already approved and an approver records approval on one of them again
- **THEN** no confirmation is shown

#### Scenario: Baseline decision
- **WHEN** a member's decision leaves every requirement of a baseline spec approved
- **THEN** no confirmation is shown

### Requirement: `SP-RV-0062` Preserve outcomes when a PR archives a reviewed change

When an updated head of the same open PR moves a reviewed change into the archive, Specmorrow SHALL retain each current outcome (APPROVED, REJECTED or CHANGES_REQUESTED), including applied outcomes (`SP-RV-0064`), on the corresponding unchanged requirement, with its original reviewer, decision time and origin. The retained outcome SHALL remain eligible for display on the resulting baseline requirement after merge (`SP-RV-0061`, `SP-RV-0063`).

#### Scenario: An approved change moves to the archive before merge
- **WHEN** an approver approves a requirement and a later head of the same PR archives the change with identical requirement text
- **THEN** the archived requirement still shows the original approval before merge and requires no second review

#### Scenario: A change request survives the archive move
- **WHEN** a requirement has CHANGES_REQUESTED and a later head archives the change with identical text
- **THEN** the archived requirement still has CHANGES_REQUESTED

#### Scenario: Archival also edits a reviewed requirement
- **WHEN** the archive move preserves one approved requirement and changes another approved requirement's wording
- **THEN** the unchanged requirement stays approved and the edited requirement has no current outcome, with its earlier approval available in history
