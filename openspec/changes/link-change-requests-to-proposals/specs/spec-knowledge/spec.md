# Spec Delta

## ADDED Requirements

### Requirement: `SP-K-0020` A change request can be read by its number
The `get_change_request` tool SHALL return one change request of a project by its number: requirement ID and heading, text at request time and current text (absent when the requirement no longer exists), quote, suggested wording, reason, replies oldest first, requester, status, outdated flag, and the pull requests proposed for it. It SHALL accept the number with or without leading zeros and in either case.

#### Scenario: A member reads a change request
- **WHEN** a member asks for `CR-0042` of a project
- **THEN** the tool returns its requirement, quote, suggestion, reason, replies, requester, status and outdated flag

#### Scenario: The number is written loosely
- **WHEN** a member asks for `cr-42`
- **THEN** the tool returns `CR-0042`

#### Scenario: An outdated request says so
- **WHEN** the requirement's text has changed since the request was made
- **THEN** the tool returns the outdated flag, the text at request time and the current text

### Requirement: `SP-K-0023` Change requests are read under the caller's own access
An unknown number, a project the caller may not read, and a discussion SHALL give the same non-disclosing not-found answer from `get_change_request`. External reviewers SHALL get the same redaction as the other tools. Nothing from the thread SHALL be logged.

#### Scenario: Unknown, unreadable and discussion look the same
- **WHEN** the number is unknown, the caller is not a member, or the number belongs to a discussion thread
- **THEN** the same not-found answer is returned in all three cases

#### Scenario: External reviewer redaction applies
- **WHEN** an external reviewer reads a change request
- **THEN** the response is redacted as the other knowledge tools redact it

### Requirement: `SP-K-0021` The proposal prompt starts from a change request
The `propose-change` prompt SHALL accept an optional change request number. With it, the prompt SHALL tell the assistant to read that change request first, to start the interview from what it holds and to ask only what is still unclear, and to tell the user when it is outdated or no longer open. The prompt SHALL NOT contain the thread's content. Without the number it SHALL behave as under `SP-K-0015`.

#### Scenario: The assistant starts from the thread
- **WHEN** a member starts the prompt with `CR-0042`
- **THEN** the prompt tells the assistant to call `get_change_request` for `CR-0042` before asking anything, and carries no quote, reason or replies

#### Scenario: Without a number nothing changes
- **WHEN** a member starts the prompt with no change request number
- **THEN** the prompt is the one defined by `SP-K-0015`

### Requirement: `SP-K-0022` A proposal can name the change request it answers
`propose_change` MAY carry a change request number. When it does, the pull request description SHALL name that change request, the pull request SHALL be recorded on the thread (`SP-C-0021`), and the number SHALL count as part of the proposal's content when a repeat is recognised under `SP-K-0013`. A number the caller cannot read, an unknown one, a discussion, or a thread that is not `OPEN` SHALL be refused with the same answer as `SP-K-0023` and SHALL create nothing.

#### Scenario: The pull request names the change request
- **WHEN** a member proposes a change with `CR-0042`
- **THEN** the pull request description names `CR-0042` and the thread of `CR-0042` lists the pull request

#### Scenario: A repeat returns the same pull request
- **WHEN** the same project, name, content and change request number are sent again
- **THEN** the pull request that exists is returned and none is added to the thread

#### Scenario: The same content for another change request is a new proposal
- **WHEN** the same name and content are sent with a different change request number after a pull request was opened
- **THEN** the request is refused as a name already in use under `SP-K-0013`

#### Scenario: An unusable change request creates nothing
- **WHEN** the number is unknown, unreadable, a discussion, or its thread is `RESOLVED`
- **THEN** no branch or pull request is created and the same not-found answer is returned

#### Scenario: A proposal without a number is unchanged
- **WHEN** a member proposes a change with no change request number
- **THEN** it behaves as under `SP-K-0013`
