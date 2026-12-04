## ADDED Requirements

### Requirement: `SP-C-0013` Members can find people to mention within their project

An active project member SHALL be able to search enabled project members by a prefix of their username or of their name, which starts with the first name, when composing a mention or choosing a requester (`SP-C-0017`). Results SHALL expose only the recipient subject, username and display name, include the owner, and exclude nonmembers. Unauthenticated requests SHALL be denied and missing or inaccessible projects SHALL return the same 404. Account-administration permissions SHALL remain unchanged.

#### Scenario: Find a teammate
- **WHEN** a project member searches for a username prefix
- **THEN** matching enabled members of that project, including its owner, are returned in deterministic username order with no email addresses, roles or credentials
- **AND** the bounded result includes whether additional matches remain, allowing a narrower search

#### Scenario: Find a teammate by first name
- **WHEN** a project member searches "ada" and the member with username `alovelace` is named Ada Lovelace
- **THEN** that member is returned, matched case-insensitively on the start of the name

#### Scenario: No matching member
- **WHEN** a prefix matches only people outside the project or disabled accounts
- **THEN** the result is empty without revealing those accounts

#### Scenario: Nonmember or anonymous lookup
- **WHEN** a nonmember, including an ADMIN who has not joined, searches project mention recipients, or an anonymous caller searches
- **THEN** nonmembers receive the same 404 as an unknown project and anonymous callers are denied

#### Scenario: Identity lookup fails
- **WHEN** identity information cannot be retrieved for eligible project members
- **THEN** the lookup reports an error that can be retried instead of returning a misleading empty result

### Requirement: `SP-C-0014` Saved thread messages retain validated mention recipients

Discussion openings, replies, change-request reasons and thread status notes SHALL accept optional mention references to enabled active project members. Recipients SHALL be bound to stable subjects and an exact @username span in the saved text. Message and mention writes SHALL be atomic and respect existing source authorization, text limits and idempotency. Plain text without mention references SHALL retain its existing behavior.

#### Scenario: Mention a teammate in supported message kinds
- **WHEN** a member saves a discussion opening, reply, CHANGES_REQUESTED reason or status note with a valid @username mention
- **THEN** the message and mention are saved together and the returned message identifies its mention span and recipient
- **AND** mention validation does not bypass requester-only status transitions, source eligibility or the 2000-character text limit

#### Scenario: Repeat or mention multiple people
- **WHEN** a saved message mentions the same teammate twice and a second teammate once
- **THEN** both occurrences are returned for rendering but each teammate receives only one entry for that message
- **AND** a later message mentioning either teammate creates its own entry

#### Scenario: Invalid or stale recipient
- **WHEN** a new write has mention references naming an unknown, disabled or nonmember recipient, a changed username, overlapping spans, or text not matching the recipient's @username
- **THEN** 400 with the existing errors[] problem shape is returned without saving a message, decision, mention or new idempotency claim
- **AND** the response does not reveal whether a rejected recipient exists outside the project

#### Scenario: Retry a mention-bearing write
- **WHEN** a supported write is replayed with the same idempotency key and content in its authorized scope
- **THEN** the existing response is replayed without duplicate messages or mention entries
- **AND** changed mention references count as changed request content under the existing idempotency rules

#### Scenario: Preserve previous mentions
- **WHEN** a recipient's username changes or the same source moves to a new revision
- **THEN** existing mentions remain bound to the original subject and message without retargeting another account or creating duplicate entries

#### Scenario: Plain text and unsupported fields
- **WHEN** a message has unselected @text or the reference occurs only in quoted requirement text, suggested wording, imported specifications, or an APPROVED or REJECTED reason
- **THEN** no mention entry is created for that text
- **AND** a caller supplying mention references on an unsupported decision outcome receives 400 without recording a decision

### Requirement: `SP-C-0015` Discussion forms offer accessible username mentions

The supported thread-message forms SHALL offer a project-scoped suggestion list when a member types @ followed by a username prefix. Choosing a person SHALL insert @username and retain its recipient reference. Editing or deleting that token SHALL remove the reference until selected again. Mention text SHALL render inertly and SHALL NOT grant access or change a thread's status or requirement decision.

#### Scenario: Choose a person by keyboard
- **WHEN** a member types @ followed by a prefix and chooses a suggestion with the keyboard
- **THEN** the list announces matching usernames and names, supports arrow keys, Enter and Escape, and inserts the selected @username at the caret
- **AND** a screen-reader label explains that choosing a person notifies them in My reviews

#### Scenario: Edit a selected mention
- **WHEN** a member changes or deletes the text of a selected @username before submitting
- **THEN** its mention reference is removed and no stale or different recipient is silently notified

#### Scenario: Suggestion lookup fails or is superseded
- **WHEN** recipient lookup fails, the project changes, or an earlier prefix request finishes after a later one
- **THEN** failures are shown with retry, obsolete suggestions do not populate the list, and ordinary text can still be submitted without mention references

#### Scenario: View a message containing markup
- **WHEN** a saved message contains a selected mention alongside HTML or script-like text
- **THEN** the message and highlighted username are displayed as inert text without executing content
