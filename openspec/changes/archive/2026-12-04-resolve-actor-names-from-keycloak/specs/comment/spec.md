# Spec Delta

## MODIFIED Requirements

### Requirement: `SP-C-0004` Members can reply to a change-request thread
A project member SHALL be able to add a reply of 1 to 2000 non-blank characters to a thread in the requested source scope. The reply SHALL record the member's subject and the server time; the member's name SHALL be resolved when the thread is read, as under `SP-RV-0007`. The response SHALL return the updated thread. Replies SHALL NOT be edited or deleted through the API. Non-members SHALL be refused, and unknown or out-of-scope threads SHALL return 404.

#### Scenario: Reply to a thread
- **WHEN** a member replies to an open thread
- **THEN** the returned thread lists the reply last with the member's current account name and time

#### Scenario: Blank reply
- **WHEN** a reply contains only whitespace
- **THEN** the request is rejected with 400

#### Scenario: Thread from another source
- **WHEN** a member replies to a PR thread through the default-branch scope
- **THEN** 404 is returned
