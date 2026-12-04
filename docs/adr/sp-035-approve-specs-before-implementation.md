# ADR sp-035: Outcomes follow verified Git provenance, approvers gate approval, and a check run gates merging

* Status: proposed
* Deciders: @mdasberg
* Date: 2026-12-04

Technical Story: [approve-specs-before-implementation](../../openspec/changes/approve-specs-before-implementation/proposal.md)

## Context and Problem Statement

OpenSpec separates proposing a change from applying it. Many teams want the same split on GitHub. A specification PR that holds only the change proposal is approved in Specmorrow and merged. One or more implementation PRs then build the change and archive it.

Today Specmorrow loses the review at each hand-off:
- Decisions are scoped to their source (sp-026 rule 3). A merged PR's approvals reach only the baseline, and only after archive (`SP-RV-0061`).
- The active change on the default branch and the implementation PR therefore start with every requirement pending.
- Nothing on GitHub tells the tech team that a specification was approved.
- Any project member can approve, so an engineer can approve their own requirement edit.
- Specmorrow's `APPROVE` review (sp-034) on a PR that also contains code counts as a code review.

How can decisions survive the hand-off without applying a decision to text it did not review? How can merging be gated on approval by the right people? How can the App be kept from approving code?

## Decision Drivers

* A decision applies only to the exact text it reviewed, and only along verified Git history (sp-026 rule 3).
* The merge gate must give the same answer on every instance and must never flip back on an infrastructure error.
* Only accountable people may approve. Anyone on the project may block.
* The App's approval must not stand in for a human code review.
* The single-PR flow stays supported.
* No copying of decisions, and no backfill.

## Considered Options

* Two-PR flow: outcomes follow provenance that is persisted at sync; approvers gate approval; a check run gates merging.
* The same, but with provenance computed when read.
* Outcomes matched by path and content hash alone.
* Single PR: draft while under review, then a label and ready for review.
* Two-PR flow with a label instead of a check run.

## Decision Outcome

Chosen option: "Two-PR flow: outcomes follow provenance persisted at sync; approvers gate approval; a check run gates merging", because it keeps sp-026's provenance rule, gives one stored answer that every instance agrees on, and gives GitHub a per-commit signal that branch protection can require.

1. Specmorrow SHALL support, and SHALL NOT enforce, the two-PR flow.
2. **Provenance is persisted at sync.** Synchronization SHALL record:
   1. for each saved default-branch snapshot, the merged PRs whose merge commit it contains, verified as in `SP-RV-0061`;
   2. for each open PR head, its base snapshot: the newest saved default-branch snapshot whose source commit the head contains.

   It SHALL compute these on the instance that fetched the commits. Reads and decision writes SHALL NOT run Git. When Git cannot answer, the fact is recorded as unresolved and retried. It SHALL NOT be recorded as "not contained".
3. **Every current outcome crosses, only along recorded provenance, and only onto identical content.** Outcomes cross from a merged PR to the default-branch active change, from the default-branch active change to a PR whose base snapshot holds it, through an archive move, and from an active change to the baseline after archive. Matching path and content hash alone SHALL remain insufficient (sp-026 rule 3). For each requirement, the newest decision by decision time SHALL win among the source's own decisions and the decisions that crossed. A decision that crossed SHALL keep its reviewer, time and origin. It SHALL be derived when read, never copied, so it never creates audit events or analytics credit.
4. **Only approvers approve.** Only a project approver, or the change's requester (`SP-RV-0052`), MAY record `APPROVED`. Any member MAY reject or request changes. Decision import (sp-030) and carry-forward (sp-033) are unchanged.
5. **The App approves only specification-only PRs.** It SHALL submit an `APPROVE` review (sp-034, `SP-RV-0057`) only when every changed file of that head, including the previous path of a rename, lies inside a change directory imported from that PR. This narrows sp-034 rule 1. The App cannot withdraw its approval when code is pushed later (sp-034 rule 5). Repositories that rely on it SHALL enable "Dismiss stale pull request approvals when new commits are pushed".
6. **The check run is opt-in per project.** When enabled, Specmorrow SHALL publish a `Specmorrow requirements` check run on each open PR head. Its result is derived from the effective outcomes. It SHALL be recomputed when any input changes: PR sync, default-branch sync, decisions on either source, approver or requester changes, or enabling the check. GitHub Apps SHALL then be granted `Checks: write`. This amends sp-034 rule 1. sp-034 rule 5 is unchanged: Specmorrow does not merge, dismiss reviews or change repository settings.
7. **Writes use scoped tokens.** Installation tokens SHALL be requested per purpose, with the minimum `permissions` and a single repository (implemented by `harden-github-discovery`). Discovery and Git fetch use read-only tokens. This refines sp-025 and sp-029.
8. **The default branch is synchronized by the PR sweep when its head moved.** This amends the sp-026 consequence "baseline synchronization remains manual", so inherited outcomes do not wait for a person.

### Positive Consequences

* The specification is approved once, by an accountable person. Implementation PRs inherit every requirement they do not change, and only edited requirements need approval again.
* GitHub shows a required, per-commit signal that cannot be set by hand and that never flips because of a cache miss.
* The App approves only specification text.

### Negative Consequences

* Breaking for single-PR teams: a PR that mixes code and specifications no longer gets the App's approval. Those teams enable the check instead.
* Projects must designate approvers. On migration, existing members become approvers.
* Operators who enable the check must grant `Checks: write`. If branch protection requires the check, merging waits for Specmorrow, and an outage needs a repository admin to bypass.
* Checks can lag a push by up to one 15-minute sweep. Manual refresh remains available.
* More stored state: provenance per snapshot and per PR head, and one check row per head.

## Pros and Cons of the Options

### Provenance computed when read

* Good, because it adds no tables.
* Bad, because the Git cache is per instance and can be locked or missing objects, so instances disagree and a published check flips.
* Bad, because it puts Git processes inside reads and decision-write transactions.

### Path and content hash alone

* Good, because it needs no ancestry.
* Bad, because it applies a decision to an unrelated PR that happens to contain the same text. sp-026 rule 3 rejects this.

### Single PR with draft and label

* Good, because there is one PR per change.
* Bad, because implementation commits move the head and a requirement edit can slip through.
* Bad, because the App's approval on a PR that contains code counts as a code review, and anyone with triage rights can set a label.

### Label instead of check run

* Good, because labels are easy to filter and to trigger workflows on.
* Bad, because a label is not tied to a commit and branch protection cannot require it.

## Links

* Amends [sp-026](sp-026-github-change-pr-discovery.md) (rule 3; manual baseline sync)
* Amends [sp-034](sp-034-github-app-approves-fully-approved-prs.md) (rule 1)
* Refines [sp-025](sp-025-github-app-project-source-snapshots.md) and [sp-029](sp-029-git-backed-source-acquisition.md) (token scope)
* Builds on `SP-RV-0061` and `SP-RV-0062` in [reconcile-merged-pr-approvals](../../openspec/changes/reconcile-merged-pr-approvals/proposal.md)
* [sp-030](sp-030-admin-imports-decisions-attributed-to-members.md), [sp-033](sp-033-carry-forward-imported-baseline-decisions.md)
