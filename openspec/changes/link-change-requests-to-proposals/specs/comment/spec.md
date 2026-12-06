# Spec Delta

## ADDED Requirements

### Requirement: `SP-C-0018` Each change request has a short number
Each change-request thread SHALL have a number, shown as `CR-` and at least four digits, that is unique within its project, assigned when the thread opens, never changed and never reused. Threads that already exist SHALL get numbers in the order they were opened. The number SHALL be returned with the thread, and the thread's `ref` SHALL stay as it is. Discussions SHALL NOT have a number.

#### Scenario: A new change request gets the next number
- **WHEN** a member records CHANGES_REQUESTED in a project whose last change request is `CR-0041`
- **THEN** the opened thread returns the number `CR-0042`

#### Scenario: Numbers are per project
- **WHEN** two projects each record their first change request
- **THEN** both threads return `CR-0001`

#### Scenario: Existing threads are numbered in order
- **WHEN** a project already has three change-request threads and the number is introduced
- **THEN** they are numbered `CR-0001` to `CR-0003` by the time each was opened, and a discussion has no number

#### Scenario: A discussion has no number
- **WHEN** a member starts a discussion
- **THEN** the thread returns no number

### Requirement: `SP-C-0019` Members can copy a change request's number
The thread card and the side panel SHALL show the number of a change request with a copy action. Copying SHALL confirm to the member that the number was copied.

#### Scenario: Copy the number
- **WHEN** a member chooses the copy action next to `CR-0042`
- **THEN** `CR-0042` is on the clipboard and the member sees that it was copied

### Requirement: `SP-C-0020` An open change request can be turned into a change proposal
An open change-request thread SHALL offer Turn into a change proposal. It SHALL show the member the command that starts the `propose-change` prompt in an AI client for that change request, with a copy action, and a plain sentence for clients without prompts. It SHALL be offered only to members who can write in the project and only while the thread is `OPEN`. Who may propose stays decided by `SP-K-0014` when the proposal is sent.

#### Scenario: The command names the change request
- **WHEN** a member who may propose chooses Turn into a change proposal on `CR-0042`
- **THEN** they see `/mcp__specmorrow__propose-change CR-0042` with a copy action

#### Scenario: Not offered on a closed thread
- **WHEN** a thread is `ADDRESSED` or `RESOLVED`, or is a discussion
- **THEN** the action is not offered

#### Scenario: Not offered to someone who cannot write
- **WHEN** a viewer who is not a member of the project sees an open change request
- **THEN** the action is not offered

### Requirement: `SP-C-0021` A thread shows the pull requests proposed for it
A change-request thread SHALL list the pull requests opened by `propose_change` for it, each with its number, oldest first. A thread with none SHALL show none. The list SHALL be returned with the thread and SHALL NOT change the thread's status.

#### Scenario: A proposal appears on the thread
- **WHEN** a pull request is opened for `CR-0042` through `propose_change`
- **THEN** the thread of `CR-0042` lists that pull request and stays `OPEN`

#### Scenario: Several proposals are all listed
- **WHEN** two pull requests with different change names are opened for the same change request
- **THEN** the thread lists both, oldest first
