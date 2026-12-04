## ADDED Requirements

### Requirement: `SP-RV-0057` An approved PR change is approved on GitHub

When a member records a decision (`SP-RV-0002`) on a PR source and, after it is saved, every requirement of every change imported from that PR at its saved head commit is APPROVED, the system SHALL submit one GitHub pull request review with event `APPROVE` on that head commit, using the project's GitHub App installation. The review body SHALL say the changes were approved in Specmorrow and list each change and requirement with the display name of the member whose current decision approved it; it SHALL NOT contain email addresses, subjects or database identifiers. The system SHALL submit at most one approval per repository, PR and head commit. It SHALL submit after the decision is saved; a GitHub failure SHALL NOT fail or roll back the decision. Transient GitHub failures SHALL be retried; a refused review (missing permission, closed PR) SHALL NOT be retried. Before submitting, the system SHALL skip the approval when the PR is no longer open on GitHub or its head commit differs from the saved head commit. A later decision that leaves a requirement not approved SHALL NOT dismiss a submitted review. Decision imports and baseline decisions SHALL NOT submit a review.

#### Scenario: Last requirement approved
- **WHEN** PR 42 at head `abc123` imports change `add-profile` with three requirements, two are approved, and a member approves the third
- **THEN** the decision is saved and returned as before
- **AND** one GitHub review with event `APPROVE` and commit `abc123` is submitted on PR 42, naming `add-profile`, its three requirements and the member who approved each

#### Scenario: PR with several changes
- **WHEN** PR 42 imports changes `add-profile` and `add-export`, and every requirement of `add-profile` but not of `add-export` is approved
- **THEN** no GitHub review is submitted
- **AND** when the last requirement of `add-export` is approved, one review lists both changes

#### Scenario: Not every requirement approved
- **WHEN** a decision leaves a requirement of the PR pending, rejected or with changes requested
- **THEN** no GitHub review is submitted

#### Scenario: Approval already submitted for the head commit
- **WHEN** a member records another approval on PR 42 after an approval was submitted for head `abc123`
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
