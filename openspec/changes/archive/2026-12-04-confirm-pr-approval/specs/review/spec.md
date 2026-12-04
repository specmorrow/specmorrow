---
sidebar_label: Review
---

## ADDED Requirements

### Requirement: `SP-RV-0058` The reviewer is told when their decision approves a PR
When a member's decision (`SP-RV-0002`) on a PR source is saved and, after it, every requirement of every change imported from that PR at its saved head commit is APPROVED, while before it at least one was not, the page SHALL show that member a non-blocking confirmation. The confirmation SHALL name the PR number and say that Specmorrow will approve the PR on GitHub (`SP-RV-0057`). It SHALL offer an action that opens the project's Changes section and a control that dismisses it. The page SHALL NOT open another view or move focus on its own, and the confirmation SHALL be announced politely, never as an alert. No confirmation SHALL be shown for baseline decisions, for a decision after which any requirement of the PR is not approved, for a decision on a PR that was already fully approved, or to other members.

#### Scenario: Last requirement of the PR approved
- **WHEN** PR 42 has two changes, every requirement but one is approved, and a member approves the last one
- **THEN** that member stays on the requirement and sees "All requirements of PR #42 are approved. Specmorrow will approve the pull request on GitHub."
- **AND** the confirmation offers "Back to changes" and a dismiss control

#### Scenario: Back to changes
- **WHEN** the member chooses "Back to changes" on the confirmation
- **THEN** the project's Changes section opens and the confirmation is gone

#### Scenario: PR not yet fully approved
- **WHEN** a member approves a requirement and another requirement of the PR is still pending, rejected or has changes requested
- **THEN** no confirmation is shown

#### Scenario: PR already fully approved
- **WHEN** every requirement of PR 42 is already approved and a member records approval on one of them again
- **THEN** no confirmation is shown

#### Scenario: Baseline decision
- **WHEN** a member's decision leaves every requirement of a baseline spec approved
- **THEN** no confirmation is shown

### Requirement: `SP-RV-0059` A PR change shows its GitHub approval status
The system SHALL return, for one PR source of a saved snapshot, the outcome of the GitHub approval for its saved head commit (`SP-RV-0057`): `NONE` when no approval was attempted, `SUBMITTED` when GitHub accepted it, `SKIPPED` when the PR was closed, merged or at another head commit, and `REFUSED` when GitHub refused it. Access SHALL follow `SP-RV-0001`: a caller outside the project, an unknown snapshot or an unknown PR source SHALL get the same non-disclosing 404. The response SHALL NOT contain database identifiers. A PR change page SHALL show the status as "Approved on GitHub", "Not sent to GitHub: the pull request was closed, merged or changed" or "GitHub refused the approval", and show nothing for `NONE`. Right after the viewer's own decision showed the `SP-RV-0058` confirmation, the page SHALL show "Sending approval to GitHub" until a later read returns another outcome. A submitted approval SHALL stay `SUBMITTED` when a later decision removes an approval, because the GitHub review is not dismissed.

#### Scenario: Approval accepted by GitHub
- **WHEN** a member opens a change of PR 42 whose head `abc123` was approved on GitHub
- **THEN** the change page shows "Approved on GitHub"

#### Scenario: Approval refused
- **WHEN** GitHub refused the approval of PR 42 at head `abc123`
- **THEN** the status is `REFUSED` and the change page shows "GitHub refused the approval"

#### Scenario: Sending after the completing decision
- **WHEN** a member's decision shows the `SP-RV-0058` confirmation and the status read still returns `NONE`
- **THEN** the change page shows "Sending approval to GitHub"

#### Scenario: Head commit without an attempt
- **WHEN** PR 42 was approved on GitHub at head `abc123`, and a new snapshot saves head `def456` with no approval attempt
- **THEN** the status for `def456` is `NONE` and the change page shows no GitHub status

#### Scenario: Approval withdrawn after submission
- **WHEN** after a submitted approval a member requests a change on a requirement of PR 42
- **THEN** the status stays `SUBMITTED`

#### Scenario: Unauthorized or unknown PR source
- **WHEN** a caller outside the project, or a caller naming an unknown snapshot or PR source, reads the status
- **THEN** the same non-disclosing 404 is returned
