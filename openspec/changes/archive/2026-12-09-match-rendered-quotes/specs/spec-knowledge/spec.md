## MODIFIED Requirements

### Requirement: `SP-K-0013` An agreed draft becomes a change pull request

The change proposal tool SHALL open one pull request that adds the drafted change files under `openspec/changes/<name>/`, against the default branch. It SHALL NOT merge, its title and the commit message SHALL follow Conventional Commits (`docs(openspec): propose change <name>`), and its description SHALL name the requester by display name only. It SHALL create nothing when the conflict check finds an unknown target, an existing requirement being added, a duplicate ID or a dangling reference. Other findings SHALL be listed in the description.

#### Scenario: A clear draft opens a pull request
- **WHEN** a member proposes a change named `add-cover-limits` with a proposal and one delta spec that raises no blocking finding
- **THEN** a pull request titled `docs(openspec): propose change add-cover-limits`, adding exactly those files under `openspec/changes/add-cover-limits/`, is opened against the default branch, and the response gives its number and link

#### Scenario: Blocking finding stops the proposal
- **WHEN** a member proposes a delta that modifies a requirement the baseline does not define
- **THEN** no pull request is created and the response lists the finding

#### Scenario: Advisory findings travel with the pull request
- **WHEN** a member proposes a change that another open pull request also modifies
- **THEN** the pull request is opened and its description names the other pull request

#### Scenario: The change name is already in use
- **WHEN** the repository already has a change folder, or an open proposal branch, with the requested name and different content
- **THEN** the request is rejected, names the existing pull request when there is one, and creates nothing

#### Scenario: Repeating a proposal does not duplicate it
- **WHEN** a member sends the same project, name and content again after the pull request was opened
- **THEN** the response returns the pull request that already exists and no second one is opened

#### Scenario: The pull request appears in Specmorrow
- **WHEN** the next discovery of open change pull requests runs after a proposal
- **THEN** the pull request is listed as an open change of the project

## ADDED Requirements

### Requirement: `SP-K-0024` The proposal's questions and answers are posted on the change request

The change proposal tool MAY take the questions the assistant asked the requester and the answers it got, at most 20, each side at most 2000 characters. When the proposal answers a change request, the system SHALL post them as one reply by the calling member on that change request before it opens the pull request. Without a change request they SHALL be dropped. A pair without a question or an answer SHALL be rejected before anything is claimed or sent.

#### Scenario: Questions and answers reach the change request

- **WHEN** a member proposes a change for `CR-0001` with one question and its answer
- **THEN** a reply holding that question and answer is on `CR-0001`, posted by that member, before the pull request opens

#### Scenario: No change request

- **WHEN** a member proposes a change without a change request but with questions and answers
- **THEN** the pull request opens and no reply is posted

#### Scenario: A pair has no answer

- **WHEN** a clarification has a blank answer
- **THEN** the request is rejected and nothing is claimed or sent
