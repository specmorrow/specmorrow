---
sidebar_label: Comment
---

# Comment Specification

## Purpose
Discussion threads attached to requirements under review, so reviewers and authors can resolve a requested change in Specmorrow instead of in side channels.

## Requirements

### Requirement: `SP-C-0001` Requesting a change opens a thread
When a project member records `CHANGES_REQUESTED` on a requirement under `SP-RV-0002`, the system SHALL open a change-request thread for that requirement in the same source scope as the decision. The thread SHALL start in status `OPEN`, name the requesting member and the request time, and use the decision reason as its opening message. `APPROVED` and `REJECTED` decisions SHALL NOT open a thread.

#### Scenario: Request a change
- **WHEN** a member records CHANGES_REQUESTED with a reason on a requirement
- **THEN** listing that change's threads returns one OPEN thread for the requirement with the member as requester and the reason as opening message

#### Scenario: Approval opens no thread
- **WHEN** a member records APPROVED on a requirement
- **THEN** no thread is opened

#### Scenario: Repeated request opens another thread
- **WHEN** a member records CHANGES_REQUESTED twice on the same requirement
- **THEN** two threads are returned for that requirement

### Requirement: `SP-C-0002` A change request can quote a passage and suggest wording
A `CHANGES_REQUESTED` decision MAY carry a quoted passage and suggested wording, each at most 2000 characters. The quote SHALL appear in that requirement's text, scenarios included, in the decided revision, ignoring Markdown emphasis markers, line-leading list, heading and blockquote markers, link targets, backslash escapes and whitespace differences, so text selected from the rendered page matches its source. Both are stored on the opened thread and returned with it. A quote or suggestion on another outcome, or a quote not found in the requirement, SHALL be rejected with 400 and SHALL NOT record a decision.

#### Scenario: Request a change on a passage with suggested wording
- **WHEN** a member requests a change quoting a sentence of the requirement and suggesting replacement wording
- **THEN** the opened thread returns that quote and suggestion

#### Scenario: Quote selected across rendered Markdown
- **WHEN** a member quotes text selected from the rendered requirement that spans a heading, list item or link
- **THEN** the quote is accepted

#### Scenario: Quote not in the requirement
- **WHEN** the quote does not appear in the requirement's text
- **THEN** the request is rejected with 400 and no decision or thread is recorded

#### Scenario: Quote on an approval
- **WHEN** an APPROVED decision carries a quote or suggestion
- **THEN** the request is rejected with 400

### Requirement: `SP-C-0003` Members can read a change's change-request threads
A user with read access SHALL be able to list the change-request threads of one active or PR change in a saved snapshot, most recent activity first. Each thread SHALL return its reference, kind, file path, requirement heading, status, outdated flag, quote, suggestion, requested requirement text, requester, request time and messages oldest first. PR changes SHALL return only threads of that PR source. Unknown, inaccessible or archived scopes SHALL return one non-disclosing 404.

#### Scenario: List threads of a change
- **WHEN** a member lists the threads of a change with two change requests
- **THEN** both threads are returned with their messages and requested requirement text, the most recently active first

#### Scenario: PR threads are source scoped
- **WHEN** threads exist for the same change path on the default branch and in a PR
- **THEN** the PR listing returns only the PR's threads

#### Scenario: Unauthorized, unknown or archived scope
- **WHEN** a nonmember, an unknown snapshot or change, or an archived change is requested
- **THEN** the same non-disclosing 404 is returned and unauthenticated callers are denied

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

### Requirement: `SP-C-0005` Change-request threads follow a status lifecycle
A member SHALL be able to mark an `OPEN` change-request thread `ADDRESSED`; discussions have no `ADDRESSED` status. Only the thread's requester, or the member who entered a change request on the requester's behalf, SHALL be able to mark an `OPEN` or `ADDRESSED` thread `RESOLVED`, or reopen an `ADDRESSED` or `RESOLVED` thread to `OPEN`. A status change MAY carry a note of at most 2000 characters and SHALL be kept as a thread message with member and time. Other transitions SHALL return 409; any other member resolving or reopening SHALL get 403.

#### Scenario: Author marks a request addressed
- **WHEN** a member who did not request the change marks an open thread addressed with a note
- **THEN** the thread is ADDRESSED and its last message records the status change and note

#### Scenario: Requester resolves
- **WHEN** the requester resolves an addressed thread
- **THEN** the thread is RESOLVED

#### Scenario: Requester reopens
- **WHEN** the requester reopens a resolved thread
- **THEN** the thread is OPEN again

#### Scenario: Member who entered the request resolves
- **WHEN** the member who entered a change request on a teammate's behalf resolves or reopens it
- **THEN** the status changes as it would for the requester

#### Scenario: Someone else resolves
- **WHEN** a member who neither requested nor entered the change resolves a thread
- **THEN** 403 is returned and the status is unchanged

#### Scenario: Invalid transition
- **WHEN** a member marks a resolved thread or a discussion addressed
- **THEN** 409 is returned and the status is unchanged

### Requirement: `SP-C-0006` Threads report when their requirement changed
A thread SHALL be returned as outdated when the requirement it was requested on is missing from the viewed revision or its content differs from the content at request time. Being outdated SHALL NOT change the thread's status.

#### Scenario: Requirement edited after the request
- **WHEN** a later revision changes the requirement's content
- **THEN** the thread is returned as outdated in that revision and keeps its status

#### Scenario: Requirement unchanged
- **WHEN** the viewed revision has the same requirement content as at request time
- **THEN** the thread is not outdated

### Requirement: `SP-C-0007` Workspace shows change-request threads beside the requirement
The requirement page SHALL keep the requirement text, or its comparison, in its main column and show the Decisions and Discussions sections and the selected thread in its side panel (`SP-RV-0040`). Each quoted passage or scenario SHALL carry a numbered marker matching its thread. The side panel SHALL show the thread with status, outdated label, quote, suggestion as removed/added text, messages, reply form and allowed status actions. Every thread SHALL be listed in the Discussions section as one row, resolved threads behind a toggle. Thread text SHALL be rendered as text.

#### Scenario: Discuss a change request
- **WHEN** a member opens a requirement with an open thread, selects it and replies
- **THEN** the requirement text stays in the main column, the thread is shown in the side panel, and the reply appears without a page reload

#### Scenario: Marker opens its thread
- **WHEN** a member selects the numbered marker on a quoted passage
- **THEN** the side panel shows that thread

#### Scenario: Requester sees resolve actions
- **WHEN** the requester views an addressed thread
- **THEN** Resolve and Reopen are offered, and other members are offered neither

### Requirement: `SP-C-0008` Workspace lists all threads of a change

The comparison view SHALL show the number of open, addressed and resolved threads of the change and SHALL open all its change requests and discussions in a drawer with status filters and a "Waiting on me" filter. "Waiting on me" SHALL show threads the viewer requested that are addressed or outdated and not resolved. Selecting a thread SHALL close the drawer and open its requirement page with that thread in the Discussions tab (`SP-RV-0051`). The requirement list SHALL show unresolved thread counts.

#### Scenario: Find requests waiting on me

- **WHEN** the requester of an addressed thread turns on "Waiting on me"
- **THEN** the list shows that thread and hides threads waiting on others

#### Scenario: Jump to a thread

- **WHEN** a member selects a thread in the drawer
- **THEN** the drawer closes and that thread's requirement page opens with the thread in the Discussions tab

### Requirement: `SP-C-0009` Request a change on selected text
Request change on the requirement page SHALL open a draft in its side panel (`SP-RV-0041`). The draft SHALL let the member attach the passage selected in the proposed requirement text and suggested wording. Each proposed scenario SHALL offer Request change, which opens the draft with the scenario quoted by its title.

#### Scenario: Request a change on selected text
- **WHEN** a member selects a sentence in the proposed requirement and records Request change with suggested wording
- **THEN** a thread appears in the side panel with that sentence quoted and the suggestion shown as removed and added text

#### Scenario: Request a change on a scenario
- **WHEN** a member chooses Request change on a proposed scenario and records it with a reason
- **THEN** the thread quotes that scenario and the scenario shows the thread's numbered marker

### Requirement: `SP-C-0010` Compare an outdated request with the current text
For an outdated thread, the comparison view SHALL offer a "Since request" view that compares the requirement text the thread was requested on with the requirement's current proposed text, in place of the usual comparison with the baseline.

#### Scenario: Re-review after a new revision
- **WHEN** a requester opens a requirement whose thread is outdated and chooses "Since request"
- **THEN** the main column shows the lines removed and added since the request

### Requirement: `SP-C-0011` Members can start a discussion on a requirement
A project member SHALL be able to start a discussion thread on a requirement of an active or PR change, or of a current baseline spec, in a saved snapshot, with an opening message of 1 to 2000 non-blank characters and without recording a decision or quoting text. The discussion SHALL start `OPEN`, name the member and time, and otherwise behave like a change-request thread for listing, replies, outdated flag and resolving. Unknown requirements SHALL return 404; non-members SHALL be refused.

#### Scenario: Start a discussion
- **WHEN** a member starts a discussion on a requirement with a question
- **THEN** listing the change's threads returns an OPEN discussion with the question as opening message and no decision is recorded

#### Scenario: Start a discussion on a baseline requirement
- **WHEN** a member starts a discussion on a requirement of a current baseline spec
- **THEN** listing that spec's threads returns an OPEN discussion holding the requirement text, with the question as opening message, and no decision is recorded

#### Scenario: Unknown requirement or blank message
- **WHEN** a member starts a discussion on a requirement that is not in the change or baseline spec, or with a blank message
- **THEN** 404 or 400 is returned and no thread is created

### Requirement: `SP-C-0012` Workspace lets members start a discussion
The requirement page SHALL let members start a discussion on its requirement from the side panel without choosing a decision or selecting text. Discussions SHALL be labelled as discussions, SHALL NOT offer Mark as addressed, and SHALL appear in the Discussions section with member and reply count, not in the Decisions section.

#### Scenario: Ask a question about a requirement
- **WHEN** a member starts a discussion from the side panel
- **THEN** the discussion appears in the side panel, labelled as a discussion, and the Discussions section lists it while the Decisions section does not change

### Requirement: `SP-C-0016` Members can request a change on behalf of another member

When recording CHANGES_REQUESTED, a member SHALL be able to name another enabled, active member of the same project as the requester. The opened thread SHALL record that member as its requester and the recording member as the member who entered it. The decision and its audit trail SHALL remain the recording member's, and the chosen requester SHALL see the request in My reviews.

#### Scenario: Request on behalf of a teammate
- **WHEN** a member records CHANGES_REQUESTED with a teammate as requester
- **THEN** the thread shows the teammate as requester and the recording member as the one who entered it
- **AND** the decision, its reason and the audit trail are attributed to the recording member, and the teammate's own decision is unchanged

#### Scenario: Requester sees it in My reviews
- **WHEN** a member requests a change on behalf of a teammate
- **THEN** the teammate's My reviews lists the request as raised on their behalf, with author, time, reason and a link to the thread

#### Scenario: Invalid requester
- **WHEN** the named requester is unknown, disabled, not an active member of the project, or a requester is named on an APPROVED or REJECTED decision
- **THEN** 400 with the existing errors[] problem shape is returned, without recording a decision, thread or idempotency claim, and without revealing whether the account exists

#### Scenario: Retry a request on behalf of a teammate
- **WHEN** the same request is retried with the same idempotency key, or with a different requester under that key
- **THEN** the original result is replayed without a second thread, or 409 is returned for the changed requester

#### Scenario: No requester chosen
- **WHEN** a member records CHANGES_REQUESTED without naming a requester, or names themselves
- **THEN** the thread is requested and entered by that member, as before

### Requirement: `SP-C-0017` Workspace lets members choose a change request's requester
The Request change form SHALL offer a Requester field that searches the project's members and defaults to the signed-in member. A thread entered on someone's behalf SHALL name both people.

#### Scenario: Choose a requester in the workspace
- **WHEN** a member opens Request change, searches the Requester field and chooses a teammate by keyboard or pointer
- **THEN** the recorded change request names the teammate as requester, and the thread header reads "<teammate> requested a change · entered by <member>"
- **AND** clearing the field returns it to the signed-in member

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
