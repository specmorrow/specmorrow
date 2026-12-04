## Context

`SP-RV-0057` (change `approve-pr-when-change-approved`, ADR sp-034) has `RequirementDecisionMutationService.record` publish `PullRequestChangesApproved` when, after the save, every requirement of every change of the PR is approved. After commit, `PullRequestApprovalListener` claims a `pull_request_approval` row (unique on repository id, PR number and head SHA) and records `SUBMITTED`, `SKIPPED` or `REFUSED`. A committed row is never `PENDING`. The decision response is the updated `ChangeReviewSummaryDto` of one change only. Nothing reports the GitHub outcome.

In the frontend, `ProjectOverview.loadReviews` already loads the summaries of every change of every open PR into `reviews`, keyed `pr:<repositoryId>:<number>:<changePath>`. `recordDecision` replaces the decided change's entry with the response. The Changes section is the `section` input `'changes'`, which the component changes through its `sectionChange` output. `ds-alert` has only `danger` (role `alert`) and `warning` (role `status`) tones.

Applicable ADRs: sp-001/003/008 (itest structure, named request helpers, fixtures), sp-004 (one mutation and one query service per aggregate), sp-005 (comments state invariants), sp-011 and sp-019 (no surrogate IDs, non-disclosing 404), sp-014 (module boundaries: the read stays in the review module that owns `pull_request_approval`), sp-015 (OpenAPI first), sp-018 and sp-024 (Spring conventions, explicit types), sp-023 (design-system components), sp-034 (the approval itself). No ADR change is needed.

## Goals / Non-Goals

**Goals:** tell the reviewer whose decision completed the PR's approval what will happen on GitHub, without taking them off the page. Show each PR change's GitHub approval outcome for its saved head commit.

**Non-Goals:** automatic redirects or modal dialogs. Polling or push updates of the status. Retrying or re-sending a refused approval from the UI. Showing the status in PR lists or My reviews. Notifying other members.

## Decisions

### Detect completion in the frontend from the loaded PR summaries

`recordDecision` checks the summaries of the decided PR (keys with prefix `pr:<repositoryId>:<number>:`) before and after it applies the response. It uses the same rule as `publishWhenApproved`: at least one change has requirements, and every requirement of every change is `APPROVED`. The confirmation shows only on the transition from not approved to approved. Because only the deciding member's browser runs this, other members never see it. Alternative: add a `pullRequestApproved` flag to the decision response. Rejected: `ChangeReviewSummaryDto` is shared by every summary read, and the frontend already holds all summaries of the PR.

### Non-blocking `success` alert, explicit "Back to changes"

The confirmation is a `ds-alert tone="success"` above the requirement content, with role `status`. It has a "Back to changes" button (`dsAlertAction`) that emits `sectionChange('changes')` and closes the open files, and a dismiss button. The alert gains a `success` tone (role `status`, success colour tokens) and the design-system README documents it. Alternative: a `ds-dialog` and a redirect. Rejected: it interrupts the reviewer right after a decision, takes them away from the requirement they may want to re-check, and claims success before the asynchronous GitHub call has finished.

### Status read in the review module

New `GET /api/projects/{ref}/openspec/snapshots/{commitSha}/pull-request-approval?pullRequest=&sourceRepository=` (`getPullRequestApproval`) returns `PullRequestApprovalDto { status: NONE | SUBMITTED | SKIPPED | REFUSED }`. A `PullRequestApprovalQueryService` resolves the PR source the way `listChangeReviews` does (same scope check and 404), then looks up the row by the snapshot's repository id, PR number and saved head SHA. No row means `NONE`. The service does not derive a pending state on the server: decision imports and changes without requirements never trigger an approval, so "all approved, no row" does not mean an approval is on its way. Alternative: a field on `ChangePullRequestDto`. Rejected: that DTO is built in the openspec module, and reading the review module's table from there breaks sp-014.

### "Sending" is local and lasts until the next read

When the confirmation shows, the page sets a local `sending` flag for that PR and head. The change page shows "Sending approval to GitHub" while the flag is set and the last read returned `NONE`. The status is read when a PR change opens, and once more when the confirmation is dismissed or "Back to changes" is used. A refresh after a few seconds or polling is left out. Upgrade to a short single re-read if reviewers report a stale "Sending".

## Risks / Trade-offs

- If `reviews` is stale because another member decided meanwhile, the before/after check can miss or duplicate a confirmation. The server-side approval is unaffected. Accepted, because the check only drives a message.
- "Sending" can outlive a refused approval until the next read. The next open of the change shows the real outcome.
- The confirmation promises an approval that GitHub can still skip or refuse. The wording says "will approve" and the status line shows the real outcome.
