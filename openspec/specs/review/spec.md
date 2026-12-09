---
sidebar_label: Review
---

# Review Specification

## Purpose

Defines how members compare changed requirements with earlier specification text before and after a change is archived.

## Requirements

### Requirement: `SP-RV-0005` Members can compare a changed requirement with the current baseline
When a project member opens an active or PR change, the workspace SHALL show a comparison view for each delta spec in that change. "Before" SHALL be the requirement with the same heading in the matching `specs/<capability>/spec.md` of the project's saved baseline snapshot; "after" SHALL be the requirement in the change's delta spec. The comparison view SHALL list the spec's ADDED, MODIFIED, REMOVED and RENAMED requirements with their outcome and unresolved thread count, show added/modified/removed counts, and let the member move between changed specs. Selecting a requirement SHALL open its requirement page (`SP-RV-0043`), which SHALL show its comparison. The comparison SHALL offer side-by-side, unified and rendered modes, and SHALL hide unchanged lines by default. It SHALL show scenario changes classified as added, changed, removed or unchanged, and SHALL offer the raw baseline-to-delta file diff only as collapsed context. The requirement's decision controls SHALL be shown on its requirement page. All comparison content SHALL come from saved snapshot and PR files the member can already read, SHALL be rendered inertly, and SHALL NOT be fabricated when baseline content is missing.

#### Scenario: Compare a modified requirement
- **WHEN** a member opens the requirement page of a requirement a change's delta spec modifies
- **THEN** the side-by-side mode shows the baseline text as before and the delta text as after, with removed and added lines marked and counted

#### Scenario: Compare an added requirement
- **WHEN** the selected requirement is under ADDED Requirements
- **THEN** the before side is empty, every line is marked added, and all its scenarios are classified as added

#### Scenario: Compare a removed requirement
- **WHEN** the selected requirement is under REMOVED Requirements
- **THEN** the before side shows the baseline requirement, the after side states the requirement is removed, and its baseline scenarios are classified as removed

#### Scenario: Switch comparison mode
- **WHEN** a member chooses unified or rendered mode on a requirement page
- **THEN** unified shows one marked line list and rendered shows the current and proposed requirement and changed scenarios as formatted content, without leaving the requirement page

#### Scenario: Show unchanged lines
- **WHEN** a member clears "hide unchanged lines"
- **THEN** unchanged requirement lines are shown alongside the changed lines

#### Scenario: Modified requirement without content differences
- **WHEN** a MODIFIED requirement and all its scenarios match the baseline text
- **THEN** the comparison states that no content differences were detected

#### Scenario: Requirement missing from the baseline
- **WHEN** a MODIFIED or REMOVED requirement has no matching heading in the baseline spec, or no baseline snapshot is saved
- **THEN** the comparison states that no matching baseline requirement was found and shows no invented before text

#### Scenario: Navigate between changed specs
- **WHEN** a change contains several delta specs and the member uses the spec tabs or previous/next controls
- **THEN** the comparison view lists that spec's requirements and its counts

#### Scenario: Record a decision from the comparison
- **WHEN** a member records a decision on a change requirement's page
- **THEN** the decision is saved against that requirement's anchor under `SP-RV-0002` and the page stays on the same requirement

#### Scenario: Inspect the raw file diff
- **WHEN** a member expands the raw source diff
- **THEN** it shows the line diff between the baseline spec file and the delta file, labelled as context because delta files omit unchanged baseline content

#### Scenario: Compared content contains HTML
- **WHEN** baseline or delta Markdown contains raw HTML or an unsafe link
- **THEN** every comparison mode displays it inertly

### Requirement: `SP-RV-0006` Members can review an archived change's reconstructed comparison
When a project member opens an archived change that contains delta specs, the workspace SHALL show the same comparison view as for an open change. Because the current baseline already includes the archived change, "before" SHALL be reconstructed from earlier archived changes in the same snapshot: for each requirement, the most recent earlier archive whose delta for the same capability ADDED or MODIFIED that heading, following RENAMED headings backwards. An earlier REMOVED delta for that heading SHALL mean the requirement did not exist. Archives SHALL be ordered by their date prefix. The order of changes archived on the same day is not recorded, so same-day deltas to a requirement SHALL only be ordered where their content proves it: an ADDED delta comes before any other delta to that heading, and the single delta matching the current baseline came last when no later-dated archive touched the heading. When a proven same-day delta precedes the change, its text SHALL be the before text. When the same-day order is not proven, or no earlier archive defines the requirement, the view SHALL NOT show invented before text and SHALL state why: another change archived on the same day touched the requirement, or the requirement existed before the first archived change in the snapshot. The archived comparison SHALL be read only, SHALL NOT offer decision controls, and SHALL NOT show a raw file diff.

#### Scenario: Reconstruct a modified requirement from an earlier archive
- **WHEN** a member opens an archived change that modifies a requirement an earlier archive added or modified
- **THEN** the before side shows that earlier archive's text and the after side shows the archived change's text

#### Scenario: Follow a rename
- **WHEN** an earlier archive renamed the requirement to its current heading
- **THEN** the before text is taken from the most recent earlier version under its previous heading

#### Scenario: Prior text is not available
- **WHEN** no earlier archive in the snapshot defines the modified or removed requirement and no same-day archive touches it
- **THEN** the view states that the requirement existed before the first archived change in the snapshot and shows no before text

#### Scenario: Same-day order proven by content
- **WHEN** a same-day archive ADDED the requirement, or two same-day archives modified it and exactly one matches the current baseline
- **THEN** the before side shows the text of the same-day delta that preceded the archived change

#### Scenario: Same-day order not proven
- **WHEN** same-day archives touched the requirement and their content does not prove the order
- **THEN** the view states that another change archived on the same day changed it, shows no before text, and does not use any same-day text

#### Scenario: Archived comparison is read only
- **WHEN** a member views an archived change's comparison
- **THEN** no decision controls or raw file diff are shown, and the view states the change is archived and read only

#### Scenario: Bookmark an archived comparison
- **WHEN** a member reloads the URL of an archived change's delta spec
- **THEN** the archived comparison for that spec is restored

### Requirement: `SP-RV-0007` Current decisions show who decided and when
For every changed requirement with a current outcome, the change review summary SHALL return the deciding member's subject and current account name, the decision time and the reason, when given, of the latest event that determined that outcome. The name SHALL be resolved from the identity provider when read, not stored; when no account is found or the provider is unavailable, the subject SHALL be returned as the name. Pending requirements SHALL return no deciding member and time. The time SHALL be the server persistence time. The record-decision response SHALL return the same attribution.

#### Scenario: Read attribution of a current decision
- **WHEN** a member reads summaries for a change in which another member approved a requirement
- **THEN** that requirement returns APPROVED with the approving member's subject, current account name and persisted decision time

#### Scenario: Latest decision is attributed
- **WHEN** member A records CHANGES_REQUESTED and member B later records APPROVED for the same requirement content
- **THEN** the summary attributes the current APPROVED outcome to member B at B's decision time

#### Scenario: Pending requirement has no attribution
- **WHEN** a changed requirement has no decision for its current content
- **THEN** it is returned as PENDING without a deciding member or decision time

#### Scenario: Decision recorded before display names were captured
- **WHEN** a current decision event was recorded before display names were captured
- **THEN** the summary returns the deciding member's current account name, or the subject when none is found

#### Scenario: Renamed member
- **WHEN** a member who recorded a decision is later renamed in the identity provider
- **THEN** summaries and the audit trail return the new name for that decision

#### Scenario: Account without a name
- **WHEN** the deciding subject has no account in the identity provider, or the provider cannot be reached
- **THEN** the summary returns the subject as the display name and the read still succeeds

### Requirement: `SP-RV-0008` Members can read a change's decision audit trail
A project member SHALL be able to read every retained decision event for the requirements of one active or PR change in a saved snapshot, newest first. Each event SHALL return the file path, requirement heading, outcome, reason (when one was given), previous outcome for the same path and heading (or none), deciding subject and display name, persisted decision time, and whether its content hash matches the requirement's content in the requested snapshot. Events for earlier content of a requirement SHALL be included and marked as not applying to the current content. Decision events SHALL be read only: no operation SHALL update or delete them, and the audit trail SHALL NOT expose database identifiers or content hashes. PR changes SHALL return only events scoped to that PR source under `SP-RV-0004`. Missing or inaccessible projects, snapshots or changes SHALL return the same non-disclosing 404. Archived changes SHALL return 404. Unauthenticated requests SHALL be rejected.

#### Scenario: Read the full decision history of a change
- **WHEN** a member reads the audit trail of a change whose requirement was rejected and later approved
- **THEN** both events are returned newest first, the approval lists REJECTED as its previous outcome, and each event names its member and time

#### Scenario: History survives a content change
- **WHEN** a requirement was decided and a later snapshot changes that requirement's content
- **THEN** the audit trail for the later snapshot still returns the earlier event, marked as not applying to the current content

#### Scenario: Change without decisions
- **WHEN** a member reads the audit trail of a change with no recorded decisions
- **THEN** an empty list is returned

#### Scenario: PR audit trail is source scoped
- **WHEN** decisions exist for the same change path on the default branch and in a PR
- **THEN** the PR audit trail returns only the PR's events

#### Scenario: Unauthorized, unknown or archived scope
- **WHEN** a nonmember, an unknown snapshot or change, or an archived change is requested
- **THEN** the same non-disclosing 404 is returned and unauthenticated callers are denied

### Requirement: `SP-RV-0009` Workspace shows decision attribution and activity
Wherever the workspace shows a requirement's current outcome, it SHALL show who recorded that outcome and when, as "<Outcome> by <display name>" followed by the decision time in a machine-readable `time` element and the reason when one was given. The requirement page header is the exception: it shows the outcome alone (`SP-RV-0038`), and its Versions tab shows the attribution, reason and labels of each decision. A requirement's activity SHALL be the Decisions and Discussions sections of its requirement page (`SP-RV-0039`): decisions with member, time and previous outcome, and threads with kind, requester, replies and status. A change-request decision SHALL link to its thread instead of repeating its reason. The change file view SHALL list each changed requirement with its attributed outcome and a link to its requirement page instead of decision controls. After a successful decision, the attribution and Decisions section SHALL reflect the returned event without a page reload. Audit trail loading failures SHALL show that decisions are unavailable with a retry action and SHALL NOT hide the current outcome. Late results after changing project, snapshot or change SHALL NOT update the current view. Display names and reasons SHALL be rendered as text.

#### Scenario: See who decided a requirement
- **WHEN** a member opens a change with a requirement another member approved
- **THEN** the requirement shows "Approved by <name>" with the decision time in the change file view and on the Versions tab of its requirement page

#### Scenario: See a requirement's activity
- **WHEN** a member opens the requirement page of a change requirement with several decisions
- **THEN** its Decisions section lists the decisions newest first with action, member, time and previous outcome, and decisions on earlier text are labelled superseded

#### Scenario: Change request links to its thread
- **WHEN** a member views the Decisions section of a requirement whose change request opened a thread
- **THEN** the change-request line names the thread instead of repeating the reason, and selecting it shows that thread in the side panel

#### Scenario: Thread events in the activity
- **WHEN** a thread on the requirement received a reply and was marked addressed
- **THEN** the Decisions section lists no reply or status line, and the thread's row in the Discussions section shows one reply and the status Addressed

#### Scenario: Record a decision and see it attributed
- **WHEN** a member records a decision successfully on a requirement page
- **THEN** the header shows the new outcome and the Versions tab lists the new event, attributed to that member, first

#### Scenario: Activity cannot be loaded
- **WHEN** the audit trail request fails
- **THEN** the Decisions section states it is unavailable and offers retry, and the current outcome stays visible

### Requirement: `SP-RV-0010` Change requests and rejections carry a reason
Recording CHANGES_REQUESTED or REJECTED SHALL require a reason of 1 to 2000 characters after trimming surrounding whitespace. A missing, blank or longer reason SHALL be rejected with 400 and the module's `errors[]` problem response, and no event SHALL be written or idempotency key claimed. APPROVED MAY carry an optional reason under the same length limit; a blank approval reason SHALL be stored as none. The trimmed reason SHALL be stored immutably with the decision event and SHALL be part of the idempotency request content. In the workspace, the decision form SHALL offer Approve, Request change and Reject as one labelled radio group with a labelled Rationale field and a character count. Selecting Request change or Reject SHALL mark the rationale required, and Record decision SHALL stay disabled until a non-blank rationale is entered.

#### Scenario: Reject with a reason
- **WHEN** a member rejects a requirement with the reason "Conflicts with SP-PR-0003"
- **THEN** the decision is saved and the summary and audit trail return that reason

#### Scenario: Change request without a reason
- **WHEN** a member records CHANGES_REQUESTED or REJECTED with no reason or only whitespace
- **THEN** 400 is returned with an `errors[]` problem response and no decision event is written

#### Scenario: Approve without a reason
- **WHEN** a member approves a requirement without a reason
- **THEN** the decision is saved without a reason

#### Scenario: Enter a reason in the workspace
- **WHEN** a member selects Reject or Request change for a requirement
- **THEN** the rationale becomes required and Record decision stays disabled until a non-blank rationale is entered

### Requirement: `SP-RV-0001` Members can inspect change decision summaries
The system SHALL return project-member-scoped summaries for active change directories in one saved snapshot. Each summary SHALL identify the change path, name, affected capabilities, changed requirement anchors, and counts of approved, rejected, changes-requested and pending requirements. Count distinct Requirement headings only in ADDED, MODIFIED, REMOVED, and RENAMED delta sections, ignoring fenced examples. A requirement anchor SHALL include its full file path, exact heading, and content hash. Missing/inaccessible projects or snapshots SHALL return the same 404 response. No project or decision database identifiers SHALL be exposed.

#### Scenario: Read change summaries
- **WHEN** a member reads summaries for a snapshot containing active changes and archives
- **THEN** summaries contain active changes only and deduplicated delta requirement totals and capabilities

#### Scenario: No decisions are saved
- **WHEN** a change has no saved outcomes for its anchors
- **THEN** its status is Not started, recorded count is zero, and every changed requirement is pending

#### Scenario: Unauthorized or unknown scope
- **WHEN** a caller outside the project or a caller naming an unknown snapshot requests summaries
- **THEN** the same non-disclosing 404 is returned

### Requirement: `SP-RV-0002` Members record decisions against exact requirement content
A project member SHALL be able to record APPROVED, REJECTED, or CHANGES_REQUESTED for an active delta requirement in a saved snapshot. Decisions SHALL be immutable audited events scoped to project, repository, file path, exact heading, and requirement-section content hash. The latest persisted event for an anchor SHALL determine its current team outcome. A change or requirement absent from that snapshot, or an archived target, SHALL be rejected with 404. Invalid request shapes SHALL be rejected with 400. Recording SHALL accept an optional Idempotency-Key, atomically save its claim and original response with the decision event, replay the original response for matching request content in the same project/snapshot/caller scope, and reject changed content with 409 only after verifying that scope; other-scope replays SHALL return 404. Unauthenticated requests SHALL be rejected. Source edits SHALL leave prior decisions retained while changed content is pending; unchanged requirement content SHALL retain its decisions across commits. All-approved, all-rejected, and all-changes-requested completed sets SHALL show their respective status; a fully decided set with multiple outcomes SHALL show Mixed decisions; an incomplete set with decisions SHALL show In review.

#### Scenario: Record and replace a team decision
- **WHEN** a member records an outcome then records another outcome for the same requirement
- **THEN** the summary counts the latest outcome once and prior audited events remain retained

#### Scenario: Mixed or complete decisions
- **WHEN** every requirement has a recorded outcome
- **THEN** the summary shows Approved, Rejected, Changes requested, or Mixed decisions according to the outcome set

#### Scenario: Requirement content changes
- **WHEN** a later snapshot changes a previously decided requirement section
- **THEN** the changed anchor becomes pending while unchanged anchors retain decisions

#### Scenario: Invalid or inaccessible target
- **WHEN** an invalid body, unknown anchor, archived anchor, nonmember, or unauthenticated caller attempts to record a decision
- **THEN** invalid bodies return 400, unknown/archived/inaccessible targets return 404, and unauthenticated requests are denied without writing an event

#### Scenario: Decision retry is idempotent
- **WHEN** a member repeats a decision with the same idempotency key and content
- **THEN** the original response is replayed without another event; changed content in the same scope returns 409 and a different scope returns 404

### Requirement: `SP-RV-0003` Open-change cards show saved decision progress
The overview SHALL show each open change with status, recorded/total decision progress, an accessible progress indicator, affected capabilities, and an open action. Opening a change SHALL expose its requirement outcomes and decision controls alongside its saved files. Saved decisions SHALL update the card on success; failed writes SHALL retain prior displayed outcomes and offer retry. Summary-loading failures SHALL show Unavailable and a retry action instead of fabricated counts. Late results after changing project/snapshot SHALL NOT update the current view. The overview SHALL preview up to ten cards and expose All changes when more exist, so every change remains accessible.

#### Scenario: View and update decisions
- **WHEN** a member opens a change and records an outcome successfully
- **THEN** its card and requirement list reflect the returned status, counts, and progress

#### Scenario: Review request fails
- **WHEN** summary loading or decision saving fails
- **THEN** an accessible error and retry path appear and saved displayed outcomes are not fabricated or discarded

#### Scenario: Scope changes while loading
- **WHEN** the selected project or snapshot changes before a review request completes
- **THEN** obsolete results do not populate the new view

### Requirement: `SP-RV-0011` Analytics summarizes accessible saved active review sources

The authenticated workspace SHALL display saved review progress at `/analytics`, scoped to all accessible projects or one selected project. Its figures SHALL count the baseline requirements of the latest saved default-branch snapshot, and requirements in active changes SHALL be shown separately as open changes. It SHALL respect caller-scoped access, use current saved baseline/open-PR revisions, omit the bottom Sources list, and label retained/stale data above the figures. Opening analytics SHALL perform saved reads only; reload SHALL reset project scope.

#### Scenario: Open and revisit analytics
- **WHEN** an authenticated user opens or reloads `/analytics`, or returns through browser history
- **THEN** Analytics is selected and Review progress loads for All accessible projects without synchronizing GitHub, defaulting to All accessible projects on every reload

#### Scenario: Omit the Sources list
- **WHEN** the dashboard finishes loading saved review data
- **THEN** the dashboard has no Sources panel or list and ends with the Reviewers panel

#### Scenario: Select an individual project
- **WHEN** a user selects an accessible project
- **THEN** every dashboard figure and reviewer row reflects only that project's included saved sources

#### Scenario: Apply project access
- **WHEN** an ordinary member, external reviewer, or ADMIN opens analytics
- **THEN** the selector and reads respect existing caller-scoped project access and redaction, including external-reviewer redaction and ADMIN access under sp-027 without membership

#### Scenario: Count the current baseline
- **WHEN** a project has several saved default-branch snapshots
- **THEN** the figures count the baseline requirements (`SP-RV-0024`) of the latest snapshot only, whether or not an active change touches them

#### Scenario: Select current active sources
- **WHEN** a baseline and two open PRs contain the same change directory alongside archived, closed and obsolete sources
- **THEN** the open changes come from the latest readable baseline and the latest saved revision of each observed open PR; a baseline change represented in an open PR is suppressed, and each PR remains independent
- **AND** only active change directories are counted as open changes; archives, closed/merged PRs and obsolete revisions are excluded

#### Scenario: Display retained and stale source data
- **WHEN** a readable source is disconnected or its last discovery failed
- **THEN** the dashboard identifies the retained snapshot or stale saved collection in alerts above the figures with saved commit, PR identity and last successful discovery time when available, without claiming current GitHub state

### Requirement: `SP-RV-0012` Analytics counts current requirement outcomes consistently

Analytics SHALL count each current baseline requirement instance once using current team outcomes. It SHALL display Approved, Remaining, Need action, Reviewed and Total requirements with four exclusive outcome counts and a whole-number reviewed percentage. It SHALL show the requirements in open changes, and how many of them have no decision, as a separate figure that is never added to these counts. It SHALL explain the baseline scope without inferring completion or resolution.

#### Scenario: Aggregate mixed outcomes
- **WHEN** included instances contain two approved, one rejected, one changes-requested and two pending outcomes
- **THEN** the five cards show 2 Approved, 2 Remaining, 2 Need action, 4 Reviewed and 6 Total requirements, with 67% reviewed
- **AND** Approved counts APPROVED, Remaining counts PENDING, Need action counts REJECTED plus CHANGES_REQUESTED, Reviewed counts all nonpending instances, and Total requirements counts all included instances
- **AND** the status breakdown exposes exact approved, rejected, changes-requested and pending counts; reviewed percentage is rounded to the nearest whole percent

#### Scenario: Show open changes apart from the baseline
- **WHEN** the baseline has three requirements and active changes hold two requirements, one of them pending
- **THEN** Total requirements shows 3 and the open-changes figure shows 2 requirements in open changes, 1 without a decision

#### Scenario: Preserve independent scope
- **WHEN** identical requirement text appears in separate projects, changes or PRs and an exact instance is duplicated in input
- **THEN** independent instances count separately and the exact duplicate counts once, using project, repository, baseline/PR identity, change directory or capability, full requirement path, heading and content hash as identity

#### Scenario: Use current decisions after source changes
- **WHEN** saved review summaries return a replaced decision or a changed-content requirement that is now pending
- **THEN** analytics counts only the returned current outcome, without adding retained historical events

#### Scenario: No current requirements
- **WHEN** all selected saved sources are known empty or never imported
- **THEN** all cards show zero, reviewed is 0%, and explanatory empty states replace populated charts and the open-changes figure

### Requirement: `SP-RV-0013` Reviewer breakdown attributes current decisions once

Analytics SHALL attribute each current nonpending outcome once to its current reviewer, keeping stable subjects distinct and grouping missing actors as Unattributed. It SHALL show outcome counts and totals in deterministically sorted, scaled bars, with text explaining current attribution rather than historical performance. Subjects SHALL NOT appear in URLs or logs.

#### Scenario: Replace a decision actor
- **WHEN** a current outcome from one reviewer replaces another reviewer's earlier outcome
- **THEN** the requirement counts once under the current reviewer and the earlier event adds no credit

#### Scenario: Display duplicate names and missing actors
- **WHEN** two subjects share a display name and another nonpending instance has no actor metadata
- **THEN** the two actors have separate rows and the missing actor contributes to Unattributed, with pending instances excluded
- **AND** actors are grouped by stable subject and use their current account name; rows sort by total descending with deterministic name/key ties, and bars scale against the largest total with a safe denominator for empty data

#### Scenario: No reviewer activity
- **WHEN** all included requirements are pending or the source set is empty
- **THEN** an explicit no-decisions message appears without empty or invalid numerical bars

### Requirement: `SP-RV-0014` Analytics preserves completeness and accessible request states

Analytics SHALL wait for complete saved reads before publishing figures, show accessible errors and retry for failed reads, and ignore obsolete responses. It SHALL clear inaccessible content and follow existing sign-in handling. Cards, charts, attention counts and reviewer bars SHALL remain accessible and responsive with either navigation state.

#### Scenario: A source read fails
- **WHEN** one project's source or review request fails while other reads succeed
- **THEN** all five aggregate cards and percentage show unavailable rather than zero or partial totals, quantitative charts are hidden, and the failed source has an accessible announced explanation and retry
- **AND** loading feedback remains visible until all selected saved-source and review reads resolve

#### Scenario: Retry succeeds
- **WHEN** the user retries and all required saved reads succeed
- **THEN** saved reads reload for the selected scope and the unavailable state is replaced by complete figures

#### Scenario: Selection changes during loading
- **WHEN** a prior selection's requests finish after the user selects another project or leaves analytics
- **THEN** responses from obsolete selections, requests, authentication sessions or destroyed views do not update the current view and loading never displays the old selection's figures as current

#### Scenario: Access is revoked during loading
- **WHEN** a selected project becomes inaccessible or the session expires
- **THEN** inaccessible content is cleared and accessible scope is reloaded, or existing authentication handling takes over for the expired session

#### Scenario: Use charts and controls accessibly
- **WHEN** a user operates analytics by keyboard or assistive technology at narrow or wide widths with either menu state
- **THEN** controls are keyboard operable with labels and focus, loading/errors are announced, and counts and outcomes remain understandable without relying on chart color
- **AND** five metric cards, an outcome chart with equivalent textual counts, a needs-attention panel separating rejected and changes-requested counts, and reviewer bars with text alternatives are responsive with expanded or collapsed navigation

### Requirement: `SP-RV-0017` Administrators can preview a decision import

A caller with the `ADMIN` role SHALL be able to submit a named source and 1 to 5000 external review records for one saved snapshot, scoped to the default branch or one PR source under `SP-RV-0004`. The caller SHALL receive a classification of every record and the mapped account, or none, for every distinct name. A preview SHALL NOT write anything. Non-administrators SHALL receive 403, missing snapshots or sources 404, and malformed bodies 400.

#### Scenario: Preview writes nothing

- **WHEN** an administrator previews an export
- **THEN** every record is classified, every name is listed with its mapping, and no decision, thread or mapping is written

#### Scenario: Non-administrator previews

- **WHEN** a project member without `ADMIN` previews an import
- **THEN** 403 is returned

### Requirement: `SP-RV-0018` Import records are read from the review artifact format

A record SHALL carry:

- a requirement ID;
- a status: `approved`, `rejected`, `change_requested` or `decision_pending`;
- `reviewedBy` and `reviewedAt`;
- optionally a note, a content hash, a response and a resolution.

A record with no status or `decision_pending` has no decision yet and SHALL be classified `SKIPPED_NO_DECISION`. Other records missing a required field, with an unknown status, or with a note or response note over 20000 characters SHALL be `INVALID`. A note within that limit SHALL be imported in full.

#### Scenario: Record without a status

- **WHEN** a record has no status
- **THEN** it is classified `SKIPPED_NO_DECISION` and nothing is imported for it

#### Scenario: Missing reviewer

- **WHEN** a record with a status has no `reviewedBy`
- **THEN** it is classified `INVALID`

#### Scenario: Note longer than an interactive reason

- **WHEN** a `change_requested` record has a note of 5000 characters
- **THEN** it is not `INVALID`, and its commit stores the whole note as the decision's reason and as the opening message of the change-request thread

#### Scenario: Note over the import limit

- **WHEN** a record has a note of 20001 characters
- **THEN** it is classified `INVALID`

### Requirement: `SP-RV-0019` Import records are classified in a fixed precedence

A record that is not skipped or invalid SHALL take the first classification that applies:

1. `NO_ACTIVE_CHANGE`
2. `AMBIGUOUS_CHANGE`
3. `UNMAPPED_REVIEWER`
4. `NOT_A_MEMBER`
5. `ALREADY_IMPORTED`
6. `ALREADY_DECIDED`
7. `CONTENT_UNVERIFIED`
8. `MATCHED`

A requirement SHALL be matched by the ID at the start of a changed requirement heading in the source's active changes. Decisions recorded in Specmorrow, and later imports, SHALL win.

#### Scenario: Requirement outside active changes

- **WHEN** no active change in the snapshot has a changed requirement with the record's ID
- **THEN** the record is classified `NO_ACTIVE_CHANGE`

#### Scenario: Unmapped reviewer

- **WHEN** the record's reviewer, responder or resolver name has no mapping for the source
- **THEN** it is classified `UNMAPPED_REVIEWER` and the name is listed as unmapped

#### Scenario: Specmorrow decision wins

- **WHEN** the matched requirement content has a decision recorded in Specmorrow, or an imported decision with an equal or later original time
- **THEN** the record is classified `ALREADY_DECIDED`

#### Scenario: Content hash does not match

- **WHEN** the record's content hash is absent or differs from the first 12 hex characters of the SHA-256 of the matched requirement section without its heading line, trimmed
- **THEN** the record is classified `CONTENT_UNVERIFIED`

#### Scenario: Already imported

- **WHEN** the same source, requirement ID and decision time was imported before
- **THEN** the record is classified `ALREADY_IMPORTED`

### Requirement: `SP-RV-0020` Administrators can commit a decision import

An administrator SHALL be able to commit the preview request with optional `{name, accountId}` mappings and requirement IDs to include despite `CONTENT_UNVERIFIED`. Supplied mappings SHALL be saved for the source with history. All `MATCHED` and opted-in records SHALL then be imported in one transaction, and every record's classification returned, imported ones as `IMPORTED`. An unknown `accountId` SHALL return 400. A failure SHALL write nothing. The commit SHALL accept an `Idempotency-Key`.

#### Scenario: Commit with new mappings

- **WHEN** an administrator commits with mappings for every unmapped name, and every mapped person is a member
- **THEN** the matched records are imported, and later previews show those names as mapped

#### Scenario: Re-running an import

- **WHEN** the same export is committed twice
- **THEN** the second commit imports nothing and classifies the records `ALREADY_IMPORTED`

#### Scenario: Unverified content needs opt-in

- **WHEN** a `CONTENT_UNVERIFIED` record is committed without listing its requirement ID
- **THEN** it is not imported

### Requirement: `SP-RV-0021` Imported records become decisions, threads and replies

An imported record SHALL be written as follows:

- `approved` and `rejected` SHALL become `APPROVED` and `REJECTED`.
- `change_requested` SHALL become `CHANGES_REQUESTED` and open a thread under `SP-C-0001`.
- A response SHALL become a reply by its responder.
- An `approved` record with a resolution SHALL be `APPROVED` by its resolver, note as reason; on other statuses a resolution SHALL be ignored.

Events SHALL use mapped accounts, the matched content and scope, and `SP-RV-0010`.

#### Scenario: Change request with author response

- **WHEN** a `change_requested` record with a note and a response is committed
- **THEN** a `CHANGES_REQUESTED` decision is recorded with the note as reason, an `OPEN` thread is opened by the mapped reviewer, and the response is its first reply

#### Scenario: Re-requested after resolution

- **WHEN** a `change_requested` record that also carries a resolution is committed
- **THEN** it is imported as an open `CHANGES_REQUESTED` and the resolution is ignored

#### Scenario: Resolved record

- **WHEN** an `approved` record with a resolution is committed
- **THEN** an `APPROVED` decision by the mapped resolver is recorded with the resolution note as reason

### Requirement: `SP-RV-0022` Imported decisions keep their source and original time

An imported event SHALL store its source, the exported reviewer name and the original decision time. The decision time under `SP-RV-0007` SHALL remain the server persistence time. Summaries, record attribution and the audit trail SHALL return the source and original time for imported events, and none for other events. Imported events SHALL count under `SP-RV-0012` and `SP-RV-0013` for their mapped account.

#### Scenario: Read an imported decision

- **WHEN** a member reads the audit trail of a change with an imported approval
- **THEN** the event names the mapped member and returns the source and original decision time

### Requirement: `SP-RV-0023` Workspace labels imported decisions

Wherever the workspace shows decision attribution or an Activity line under `SP-RV-0009`, an imported decision SHALL also show "imported from <source>" and its original time in a machine-readable `time` element.

#### Scenario: See an imported decision

- **WHEN** a member opens a change with an imported approval
- **THEN** the requirement shows "Approved by <name>", "imported from <source>" and the original time

### Requirement: `SP-RV-0024` Members record decisions on baseline requirements

A project member SHALL be able to record APPROVED, REJECTED or CHANGES_REQUESTED on a requirement of a baseline spec (`specs/**/spec.md`) in a saved default-branch snapshot, with the rules of `SP-RV-0002`, `SP-RV-0010` and `SP-C-0001`. A baseline requirement is any `### Requirement:` heading of that file outside fenced blocks. Baseline decisions SHALL NOT be recorded on PR sources.

#### Scenario: Approve a baseline requirement

- **WHEN** a member approves a requirement of `specs/billing/spec.md`
- **THEN** the decision is saved against that path, heading and content, and attributed to the member

#### Scenario: Baseline text changes

- **WHEN** a later snapshot changes a decided baseline requirement
- **THEN** that requirement becomes pending and the earlier decision stays in its audit trail

#### Scenario: Baseline decision on a PR source

- **WHEN** a member records a decision on a baseline path with a PR source
- **THEN** 404 is returned and nothing is written

### Requirement: `SP-RV-0025` Members can read baseline decisions

A user with read access SHALL be able to list, for a saved snapshot, each baseline capability with its requirements' current outcome, attribution, reason and import fields. The capability is identified by `specs/<capability>`. The decision audit trail (`SP-RV-0008`) and the thread listing (`SP-C-0003`) SHALL accept that path in place of a change path. Missing or inaccessible scopes SHALL return the same non-disclosing 404.

#### Scenario: Read baseline outcomes

- **WHEN** a member lists baseline reviews of a snapshot with one approved baseline requirement
- **THEN** that requirement returns APPROVED with its member and time, and the others are PENDING

#### Scenario: Audit trail of a baseline capability

- **WHEN** a member reads the audit trail of `specs/billing`
- **THEN** that capability's decision events are returned newest first

### Requirement: `SP-RV-0026` Baseline spec view shows decisions

The requirement list of a baseline spec (`SP-P-0018`) SHALL show, on each requirement row, its outcome with the attribution of `SP-RV-0009` and `SP-RV-0023`, its current `contentVersion` (`SP-RV-0035`) and the number of its unresolved threads. Selecting the row SHALL open its requirement page (`SP-RV-0037`) beside the list, where members decide, discuss and read the activity; the list SHALL stay visible and mark the selected row. The list SHALL NOT expand requirements in place, show an Activity block or show decision controls.

#### Scenario: Decide in the baseline view

- **WHEN** a member opens a requirement from a baseline spec's list and approves it
- **THEN** the requirement page shows "Approved by <name>" and the list's row shows the approval, without a reload

#### Scenario: Open a requirement from the baseline view

- **WHEN** a member selects a requirement row in the list
- **THEN** that requirement's page opens beside the list, the row is marked as selected and the URL names the requirement

#### Scenario: See activity without opening the requirement

- **WHEN** a member views a requirement on version 10 with two unresolved threads
- **THEN** its row shows the outcome, "v10" and "2 open", and no activity list or decision control

### Requirement: `SP-RV-0027` Imports match baseline requirements and earlier wording

A record matching no active change SHALL be matched by ID to a default-branch baseline requirement before being `NO_ACTIVE_CHANGE`. Its hash (`SP-RV-0019`):

- matching today's text SHALL be `MATCHED`;
- matching an earlier version of the section in the file's history from the snapshot commit SHALL be `HISTORICAL`, imported on that text;
- matching no version SHALL be matched by review date (`SP-RV-0028`).

History SHALL follow renames; history not read within limits SHALL count as no match.

#### Scenario: Baseline record with current wording

- **WHEN** a record's ID and hash match a baseline requirement's current text
- **THEN** it is `MATCHED` and its import makes that requirement's outcome current

#### Scenario: Baseline record with earlier wording

- **WHEN** a record's hash matches an earlier version of the baseline requirement and it is not carried forward
- **THEN** it is `HISTORICAL`, the commit imports it as an event on earlier content, and the requirement stays PENDING

#### Scenario: Earlier wording under a former path

- **WHEN** a record's hash matches a version of the spec file committed before the file was renamed
- **THEN** it is `HISTORICAL` on that version's text

### Requirement: `SP-RV-0028` Imports match unverifiable hashes by review date

When a baseline record's hash matches no version, the import SHALL take the version of the spec file that was newest at the record's review time, by commit time, from the snapshot commit's history. If that version has the requirement, the record SHALL be `MATCHED` when that text equals today's text, otherwise `HISTORICAL` on that text, and its result SHALL show it was matched by review date. Otherwise it SHALL be `CONTENT_UNVERIFIED`.

#### Scenario: Text unchanged since review

- **WHEN** a record's hash matches no version and the requirement's text at the review time equals today's text
- **THEN** it is `MATCHED`, matched by review date, and its import makes the outcome current

#### Scenario: Text changed since review

- **WHEN** a record's hash matches no version, the requirement's text changed after the review time, and the record is not carried forward
- **THEN** it is `HISTORICAL` on the text at the review time, matched by review date, and the requirement stays PENDING

#### Scenario: Text changed since review, carried forward

- **WHEN** the same record is the requirement's newest `HISTORICAL` record and `carryForward` is set
- **THEN** it is imported on the current text, matched by review date, carried forward, and becomes the current outcome

#### Scenario: Requirement absent at review time

- **WHEN** the version at the review time has no requirement with the record's ID, or no version predates the review
- **THEN** it is `CONTENT_UNVERIFIED`

### Requirement: `SP-RV-0032` Administrators can carry forward the newest historical decision

The preview and commit SHALL accept `carryForward` (default false). When true, a requirement ID's latest `MATCHED` or `HISTORICAL` record, if `HISTORICAL`, SHALL be stored on the current text and become the current outcome. Other records SHALL stay as today. A Specmorrow decision, or an import with an equal or later original time, on the current text SHALL win (`ALREADY_DECIDED`).

#### Scenario: Carry forward a decision on earlier wording

- **WHEN** an administrator commits with `carryForward` a record whose hash matches an earlier version of a baseline requirement
- **THEN** the record is `IMPORTED` and carried forward, and the requirement's current outcome is that decision

#### Scenario: Only the newest record becomes current

- **WHEN** the export holds two `HISTORICAL` records for one requirement ID and `carryForward` is set
- **THEN** the later record becomes the current outcome and the earlier one is imported as an event on its earlier text

#### Scenario: Newer record on current wording

- **WHEN** a requirement ID has a `HISTORICAL` record and a later `MATCHED` record, and `carryForward` is set
- **THEN** the `MATCHED` record becomes current and the `HISTORICAL` one is imported on its earlier text

#### Scenario: Switch off keeps today's behaviour

- **WHEN** the same export is committed without `carryForward`
- **THEN** the `HISTORICAL` records are imported on their earlier text and the requirement stays PENDING

#### Scenario: Current decision in Specmorrow wins

- **WHEN** a member decided the requirement's current text after the record's original time and `carryForward` is set
- **THEN** the newest record is `ALREADY_DECIDED` and the member's decision stays current

#### Scenario: Preview shows what would be carried forward

- **WHEN** an administrator previews with `carryForward`
- **THEN** each record that a commit would carry forward is marked carried forward, and nothing is written

### Requirement: `SP-RV-0033` Carried-forward decisions are marked and labelled

A carried-forward decision SHALL keep the content hash of the text that was reviewed. Summaries, the audit trail and import results SHALL mark it as carried forward. Wherever the workspace shows "imported from <source>" (`SP-RV-0023`), it SHALL also show "carried forward from earlier text". A carried-forward change request SHALL open its thread with the reviewed text as requested text.

#### Scenario: Read a carried-forward decision

- **WHEN** a member reads the baseline review and the audit trail of a requirement with a carried-forward approval
- **THEN** both mark the decision as carried forward, imported from its source with its original time

#### Scenario: See a carried-forward decision

- **WHEN** a member opens a baseline spec with a carried-forward approval
- **THEN** the requirement shows "Approved by <name>", "imported from <source>" and "carried forward from earlier text"

#### Scenario: Carried-forward change request

- **WHEN** a carried-forward `change_requested` record is committed
- **THEN** its thread opens on the current text with the reviewed text as requested text, and shows as outdated

### Requirement: `SP-RV-0029` Baseline overview shows review progress

The baseline overview SHALL show approved of total baseline requirements, a stacked bar and a count per state (approved, changes requested, rejected, pending). Each capability and domain row SHALL show a review status and its approved ratio. Status: Rejected if any rejected, else Changes requested if any, else Approved if all approved, else Not reviewed if none decided, else In review. Domain rows SHALL sum their capabilities. Failed loads SHALL show Unavailable with retry, not counts.

#### Scenario: Show baseline progress

- **WHEN** a member opens the overview of a snapshot with 62 baseline requirements of which 34 are approved
- **THEN** the overview shows "34 of 62 requirements approved", the bar and the count per state

#### Scenario: Roll up a capability

- **WHEN** a capability has 14 approved, 2 changes requested and 4 pending requirements
- **THEN** its row shows Changes requested and "14/20 approved"

#### Scenario: Roll up a domain

- **WHEN** a domain holds one approved capability and one capability with a rejected requirement
- **THEN** the domain row shows Rejected and the summed approved ratio

#### Scenario: Nothing decided yet

- **WHEN** no requirement of a capability has a decision
- **THEN** its row shows Not reviewed and "0/N approved"

#### Scenario: Review data fails to load

- **WHEN** the baseline reviews cannot be loaded
- **THEN** the progress and the review columns show Unavailable with a retry action, and the rest of the table stays usable

### Requirement: `SP-RV-0030` Baseline overview filters by review state

The baseline overview SHALL offer the filters All, Needs a decision (any pending requirement), Blocked (any rejected or changes-requested requirement) and Approved (status Approved), each with its capability count. A capability MAY match more than one filter. The filter SHALL combine with search, keep group and project totals unchanged, and use keyboard-operable buttons with announced selection.

#### Scenario: Show only blocked specs

- **WHEN** a member selects Blocked
- **THEN** only capabilities with a rejected or changes-requested requirement are listed, and domains without one are hidden

#### Scenario: Filter with search

- **WHEN** a member selects Needs a decision and searches "review"
- **THEN** only capabilities matching both are listed and the totals above the list are unchanged

### Requirement: `SP-RV-0031` Baseline spec view summarises decisions

The overview of a baseline spec SHALL show the approved ratio and summary counts in its header. Its Purpose tab SHALL use the full available detail width without a review-status side panel. Its requirement list SHALL offer the filters All, Needs a decision, Changes requested and Rejected, each with its count. Each requirement row SHALL show its outcome and, when decided, the decider and date. A pending requirement whose latest audit-trail event is on earlier content SHALL say "Decided on earlier text".

#### Scenario: Read the spec purpose at full width

- **WHEN** a member opens the Purpose tab of a baseline spec
- **THEN** the introduction uses the available detail width without a Review status side panel, and the header retains the approved ratio and summary counts

#### Scenario: Read outcomes without expanding

- **WHEN** a member opens a baseline spec
- **THEN** each row of its requirement list shows its outcome, and decided ones show who decided and when

#### Scenario: Requirement changed after its decision

- **WHEN** a requirement was approved and its text changed in a later snapshot
- **THEN** its row shows Needs a decision with "Decided on earlier text"

#### Scenario: Filter requirements

- **WHEN** a member selects Needs a decision
- **THEN** only pending requirements are listed and the review status and counts are unchanged

#### Scenario: Decision updates the summary

- **WHEN** a member approves a pending requirement
- **THEN** its row, the spec status, the counts and the landing's row update without a reload

### Requirement: `SP-RV-0035` Decisions and threads name their content version

The audit trail (`SP-RV-0008`), the thread listing (`SP-C-0003`) and the baseline review read (`SP-RV-0025`) SHALL return a `contentVersion` for each event, thread and requirement. Per path and heading, versions SHALL be numbered along one timeline: each archived change's prior text and its added or modified text at the archive date, prior first, and each event's content at its earliest event, imported events at their original time. Archived text with the same words as an earlier or the current text SHALL share its number. Snapshot content not on the timeline gets the next number. One snapshot SHALL give the same content the same number in all reads. Content hashes SHALL NOT be exposed.

#### Scenario: Versions are numbered by first activity

- **WHEN** a requirement was approved on its first text, its text changed and a change was requested on the new text
- **THEN** the approval returns `contentVersion` 1, the change request and its thread return 2, and the baseline review returns 2 for the requirement

#### Scenario: Current text without activity

- **WHEN** a requirement with decisions on versions 1 and 2 changes again and nobody has acted on the new text
- **THEN** the baseline review returns `contentVersion` 3 for the requirement and no event returns 3

#### Scenario: Imported decision on older text

- **WHEN** a decision imported today was originally made before the first decision recorded in Specmorrow, on different text
- **THEN** the imported decision's content gets the lower number

#### Scenario: Carried-forward decision

- **WHEN** an import carried a decision forward to the current text (`SP-RV-0033`)
- **THEN** the carried-forward decision returns the current text's number

#### Scenario: Versions from archived changes without activity

- **WHEN** a requirement without decisions or threads was modified by two archived changes and the current text is the second change's text
- **THEN** the baseline review returns `contentVersion` 3: the first change's prior text is 1, its modified text 2, the second change's modified text 3

#### Scenario: Rewrapped delta

- **WHEN** an archived change's modified text has the same words as the current text but different line breaks
- **THEN** both share one number

### Requirement: `SP-RV-0036` Members can read a requirement's versions

A user with read access SHALL be able to list one requirement's versions in a saved snapshot by file path and exact heading, newest first. Each version SHALL return its `contentVersion`, whether it is the snapshot's content, its earliest event time when it has one, its text when known, and the changes that produced it. Text SHALL come from the snapshot, a thread's requested text or a saved snapshot file of the same path, never from Git. A change produced a version when the change's delta spec in the same snapshot, for the requirement's capability, adds or modifies the requirement with that version's text, ignoring differences in whitespace and line wrapping. Each such change SHALL return its path relative to the OpenSpec root, its name, whether it is applied (archived) or proposed, and its operation; applied changes first, newest archive first, then proposed changes by name. A version without such a change SHALL return no changes. Content hashes SHALL NOT be returned. Unknown or inaccessible scopes SHALL return the same 404.

#### Scenario: List versions with text

- **WHEN** a member lists the versions of a requirement with decisions on two earlier texts that are both in older saved snapshots
- **THEN** three versions are returned newest first, the newest marked current, each with its text and earliest event time

#### Scenario: Earlier text not saved

- **WHEN** a version's content exists only in an imported decision and in no saved snapshot or thread
- **THEN** that version is returned without text

#### Scenario: Version produced by an archived change

- **WHEN** an archived change modified the requirement to the text of version 2 and its delta spec is in the snapshot
- **THEN** version 2 returns that change's path, name, applied and operation `MODIFIED`, and version 1 returns no changes unless another change added its text

#### Scenario: Wording differs from the delta

- **WHEN** the requirement's current text differs from every delta section for it in the snapshot
- **THEN** the current version returns no changes

#### Scenario: Delta wrapped differently

- **WHEN** the archived delta wraps the requirement's lines differently from the synced spec but has the same words
- **THEN** the version returns that change

#### Scenario: Removal is not a version's source

- **WHEN** a change's delta spec removes the requirement
- **THEN** that change is returned for no version

#### Scenario: Unknown requirement or scope

- **WHEN** a nonmember, an unknown snapshot, or a heading that is not in the snapshot and has no events is requested
- **THEN** the same non-disclosing 404 is returned and unauthenticated callers are denied

### Requirement: `SP-RV-0037` Baseline requirements have their own page

Each baseline requirement SHALL open on a requirement page at `/projects/<internalRef>?spec=<path>&requirement=<heading>`. Direct navigation, refresh and browser history SHALL restore it after the project overview's access check. The page SHALL link back to the spec view, show the requirement's position, and link to the previous and next requirement. A heading that is not in the spec SHALL show that the requirement is not in this snapshot, with a link back to the spec.

#### Scenario: Restore a bookmarked requirement

- **WHEN** a member refreshes a requirement page URL or returns to it through browser history
- **THEN** the same requirement page is shown after the access check

#### Scenario: Move to the next requirement

- **WHEN** a member on the eighth of fifteen requirements chooses the next requirement
- **THEN** the ninth requirement's page opens and shows "9 of 15"

#### Scenario: Requirement no longer in the spec

- **WHEN** a member opens a requirement page whose heading is not in the snapshot's spec
- **THEN** the page says the requirement is not in this snapshot and links back to the spec

### Requirement: `SP-RV-0038` The requirement page shows the current version first

The page's header SHALL show the requirement ID, of any prefix, apart from its title, and under the title a status line with the current outcome without attribution or reason, a link to the discussion of a current change request (`SP-C-0001`), the date and pull request or commit of the current text when known, and the number of open changes and open discussions, each count leading to its tab (`SP-RV-0051`). The header SHALL hold the decision controls of `SP-RV-0010` for members. The Requirement tab SHALL show the current text and scenarios. The Discussions tab SHALL list each thread as a row with kind, requester, replies and status: open and addressed threads first, resolved threads behind a toggle that shows their number. Loading failures SHALL offer retry without hiding the current outcome. Late results after a navigation SHALL NOT update the page. Names, reasons and messages SHALL be rendered as text.

#### Scenario: Open a requirement page

- **WHEN** a member opens the page of a requirement with one open change request and one open discussion
- **THEN** the header shows its outcome, "2 open discussions" and the decision controls, the Requirement tab shows the current text, and the Discussions tab shows two thread rows with requester, reply count and status

#### Scenario: Requirement without activity

- **WHEN** a member opens the page of `` `PB-PC-0007` A premium is pro-rated `` with no decision, no open change and no thread
- **THEN** the header shows the ID `PB-PC-0007` apart from the title "A premium is pro-rated", and the status line reads needs a decision, no open changes and no discussions

#### Scenario: Show resolved discussions

- **WHEN** a member opens the page of a requirement with one open and two resolved threads and chooses "2 resolved" on the Discussions tab
- **THEN** the tab shows the open thread first and then the two resolved threads

#### Scenario: Threads cannot be loaded

- **WHEN** the thread listing fails
- **THEN** the page offers retry and still shows the current outcome

#### Scenario: Header shows the outcome only

- **WHEN** a member opens the page of a requirement with an imported, carried-forward approval that has a reason
- **THEN** the status line shows Approved without the decider, time, import or carry-forward labels, no reason appears under the title, and the Versions tab shows them

#### Scenario: Header links a change request to its discussion

- **WHEN** a member opens the page of a requirement whose current outcome is a change request that opened a thread
- **THEN** the status line shows Changes requested with a link instead of the reason, and choosing the link opens that thread on the Discussions tab

### Requirement: `SP-RV-0039` The requirement page groups its history by version

In the side panel, a Versions section separate from the Discussions section SHALL list every version of the requirement (`SP-RV-0036`), newest first, the current version on top, with the requirement's decision events grouped under their `contentVersion`. It SHALL NOT list replies, status changes or discussions. Like the spec page's Versions panel, the current text SHALL be a highlighted block and earlier versions entries by date, without version numbers; each version SHALL show its outcome and decision count only when it has decisions. The current version SHALL be expanded and only the three newest versions shown until the member asks for older ones. Decisions on earlier versions SHALL be labelled superseded and offer no decision controls.

#### Scenario: Show a long history

- **WHEN** a member opens the page of a requirement with decisions on ten versions
- **THEN** the Versions section shows the current text and the two versions before it, the current one expanded, and an action to show 7 older versions

#### Scenario: Versions without decisions

- **WHEN** a member opens the page of a requirement with three versions and no decisions
- **THEN** the Versions section lists the current text and the two earlier texts, with no decision count

#### Scenario: Filter the history

- **WHEN** a member opens the page of a requirement with an approval and a discussion with replies on the current version
- **THEN** the Versions section lists only the approval and the Discussions section lists only the discussion

#### Scenario: Superseded decision

- **WHEN** a member expands an earlier version with an approval
- **THEN** the approval is labelled superseded and no decision control is offered for that version

### Requirement: `SP-RV-0040` The requirement page shows the selected thread or version in a side panel

Selecting a thread row, a decision's thread link or a numbered marker SHALL show that thread in the side panel in place of its sections, with the content of `SP-C-0007` and a way back. A decision event SHALL show its version's decisions with member, time, previous outcome and reason. The selection SHALL be in the URL as `thread=<ref>` or `version=<contentVersion>`, and opening such a URL SHALL select it and expand its version in the Decisions section. An unknown selection SHALL show that the item was not found.

#### Scenario: Open a thread from the page

- **WHEN** a member selects the open change-request row
- **THEN** the side panel shows that thread with its quote and messages, and the URL contains its `thread` reference

#### Scenario: Link straight to a thread

- **WHEN** a member opens a requirement page URL with `thread=<ref>` of a resolved thread
- **THEN** the page opens with that thread in the side panel, and going back shows the Discussions section with resolved threads shown

#### Scenario: Read an earlier decision

- **WHEN** a member selects an approval on version 9
- **THEN** the panel shows the decisions of version 9 with member, time and reason, and the URL contains `version=9`

### Requirement: `SP-RV-0041` Members act on a requirement from the side panel

Request change and Reject on the requirement page SHALL open a draft in the side panel with the required rationale (`SP-RV-0010`). Request change SHALL attach the passage the member selects in the current text and optional suggested wording (`SP-C-0002`). Members SHALL be able to start a discussion from the panel (`SP-C-0011`). A saved decision, reply, status change or discussion SHALL update the panel, the Decisions section and the Discussions section without a page reload.

#### Scenario: Request a change on selected text

- **WHEN** a member selects a sentence of the current text, chooses Request change and saves it with a rationale
- **THEN** the new thread appears in the panel with the sentence quoted, the outcome shows Changes requested, the Decisions section lists the new decision first, and the Discussions section lists the new thread

#### Scenario: Start a discussion

- **WHEN** a member starts a discussion from the side panel
- **THEN** the discussion appears in the panel and as a new row in the Discussions section without a reload

### Requirement: `SP-RV-0042` Members can compare a requirement version with the one before it

Each version in the Decisions section after the first SHALL offer to show what changed from the version before it, as removed and added lines of the requirement section, using the texts of `SP-RV-0036`. When either text is not known, the page SHALL say that the earlier text is not saved instead of showing a comparison.

#### Scenario: See what changed

- **WHEN** a member chooses what changed on version 10 and versions 9 and 10 both have text
- **THEN** the lines removed and added between version 9 and version 10 are shown

#### Scenario: Earlier text not saved

- **WHEN** version 4's text is not known and a member chooses what changed on version 5
- **THEN** the page says the earlier text is not saved

### Requirement: `SP-RV-0045` The requirement page lists the changes to its requirement

The requirement page's Open changes tab SHALL list the open changes in the saved snapshot, including PR changes, whose delta spec for the requirement's capability adds, modifies, removes or renames it, by heading or former heading, each with its operation. Archived changes SHALL NOT be listed there; they appear on the versions they produced (`SP-RV-0046`). Selecting one SHALL open that change at this requirement. A requirement without open changes SHALL say so, in the tab and in the status line.

#### Scenario: See applied and proposed changes

- **WHEN** a member opens a requirement that one archived change added and one open change modifies
- **THEN** the Open changes tab lists only the open change, with "Modified", and the status line says "1 open change"

#### Scenario: Open a change at the requirement

- **WHEN** a member selects an open change in the tab
- **THEN** that change opens with this requirement selected

#### Scenario: No changes

- **WHEN** no open change in the snapshot touches the requirement
- **THEN** the status line says no open changes and the tab says no open change touches the requirement

### Requirement: `SP-RV-0043` Change requirements open the requirement page

Each requirement of an active or PR change SHALL open on the requirement page of `SP-RV-0037` to `SP-RV-0042`, at the delta spec's URL plus `requirement=<heading>`, keeping the PR source. The page SHALL link back to the change, name the delta spec, show the requirement's position among all requirements of the change in list order (`SP-RV-0060`) and its operation, and show the comparison of `SP-RV-0005` in place of the plain requirement text. It SHALL offer previous and next controls that open the neighbouring requirement of the change, in whichever delta spec it is, and a strip with one segment per requirement of the change that marks the current one. An archived change's requirement SHALL open the same page, read-only and with the requirement's baseline versions, when reached from a requirement page or its URL; the archived change's own requirement list stays inline.

#### Scenario: Open a change requirement

- **WHEN** a member selects a modified requirement in a change's requirement list
- **THEN** its requirement page opens with the comparison, the decision bar, its open threads and its Activity

#### Scenario: Position across the change

- **WHEN** a member opens the first requirement of the second delta spec of a change whose first delta spec has one requirement and whose second has one
- **THEN** the page names the change and the second spec, reads "2 of 2" and marks the second segment of the strip

#### Scenario: Step to the next spec

- **WHEN** a member selects next on the last requirement of the first delta spec
- **THEN** the first requirement of the next delta spec opens and the list marks it

#### Scenario: Restore a PR requirement

- **WHEN** a member reloads the requirement page URL of a PR change's requirement
- **THEN** the same PR revision and requirement page are restored

#### Scenario: Archived change stays inline

- **WHEN** a member selects a requirement in an archived change's own requirement list
- **THEN** the read-only comparison shows it inline and no requirement page opens

#### Scenario: Open an archived change from a requirement

- **WHEN** a member selects "Open archived review" on a version of a baseline requirement, or reloads that page's URL
- **THEN** the archived change's requirement page opens with the comparison, no decision controls, and the same New changes, Versions and Discussions panels

### Requirement: `SP-RV-0044` Members can read the versions of a PR change requirement

The versions read of `SP-RV-0036` SHALL accept a PR source under `SP-RV-0004`, as the audit trail does. For a PR source it SHALL number and list only that source's decisions and threads, and SHALL take current text from the PR revision and earlier text from thread request text. Missing or inaccessible PR sources SHALL return the same non-disclosing 404.

#### Scenario: List versions of a PR requirement

- **WHEN** a member lists the versions of a PR change requirement that has a change request on earlier text
- **THEN** the current version comes from the PR revision and the earlier version carries the thread's request text

#### Scenario: Unknown PR source

- **WHEN** a member lists versions for a PR number that is not saved for the project
- **THEN** the same non-disclosing 404 is returned

### Requirement: `SP-RV-0046` Requirement versions name the change that produced them

Each version in the requirement page's Decisions section SHALL name the changes that produced it (`SP-RV-0036`): the first one with its operation on the version row, a count of any others, and all of them when expanded. Selecting one SHALL open its comparison at this requirement (`SP-RV-0045`). A version without changes SHALL say no change was found for its text.

#### Scenario: See which change produced a version

- **WHEN** a member opens a requirement whose version 2 was produced by an archived change
- **THEN** the version 2 row names that change with its operation, and selecting it opens the change's comparison at this requirement

#### Scenario: Version without a change

- **WHEN** a member expands a version that returns no changes
- **THEN** the version says no change was found for its text and its decisions are still listed

#### Scenario: Versions unavailable

- **WHEN** the requirement's versions cannot be loaded
- **THEN** the Decisions section still lists its decisions, without change names

### Requirement: `SP-RV-0047` Requirement versions name the merge and change that introduced their text

For a baseline spec on the default branch, each version SHALL get the first-parent step (merge or direct commit, following renames) that began the newest run of steps with its words, ignoring whitespace (by hash when its text is unknown): SHA, time, pull request from the merge subject, and whether it first added the requirement. Its changes SHALL be those the step touched with a delta adding or modifying the requirement. Without history, `SP-RV-0036` applies.

#### Scenario: Change reworded while archiving

- **WHEN** a merge of pull request 7 changed the requirement's text and archived a change whose delta modifies the requirement with different wording, together with a change for another requirement
- **THEN** the version returns the merge SHA, pull request 7, and only the first change

#### Scenario: Reflow is not a new start

- **WHEN** a requirement was added in one commit and a later commit only rewrapped its lines
- **THEN** the version returns the commit that added it, marked as the initial version

#### Scenario: Text edited without a change

- **WHEN** a commit on main changed the requirement's text and touched no change folder, and later commits left the text unchanged
- **THEN** the version returns that commit and no changes

#### Scenario: Change merged without changing the text

- **WHEN** a change with a delta for the requirement was merged after the text it describes, in a step that left the text unchanged
- **THEN** the version returns the earlier step and no changes

#### Scenario: History not cached

- **WHEN** the Git history for the snapshot is not available
- **THEN** the versions return no step and their changes by text matching

### Requirement: `SP-RV-0048` Requirement page shows the merge that introduced a version

Each version on the requirement page with a step SHALL show the step's date (for the current text as "Since <date>") and the pull request number, or the short SHA when there is none. A version with a step and no changes SHALL show that it is the initial version when the step first added the requirement, otherwise that it was edited directly.

#### Scenario: See the merge of a version

- **WHEN** a member opens a requirement whose current version returns pull request 161 and one change
- **THEN** the current text shows "PR #161", "Since" the merge date and the change name

#### Scenario: See a direct edit

- **WHEN** a member opens a requirement whose current version returns a commit without pull request and no changes
- **THEN** the current text shows the short SHA, "Since" the commit date and "Edited directly"

### Requirement: `SP-RV-0049` Archived changes give versions their text

The versions read (`SP-RV-0036`) SHALL also take a version's text from an archived change's stored prior spec or its delta in the snapshot when no other source has it. Stored prior specs are snapshot data; this SHALL NOT read Git at request time.

#### Scenario: Text of an earlier version

- **WHEN** a member lists the versions of a requirement whose first version exists only as an archived change's prior text
- **THEN** that version is returned with that text

### Requirement: `SP-RV-0050` A requirement's first version is its initial text

Each sync SHALL store every baseline spec file as committed by the oldest commit touching it, following renames, with the archived changes' prior specs (sp-028). That text SHALL open each requirement's version timeline (`SP-RV-0035`), so version 1 is the text the requirement was first committed with when the spec file was created with it.

#### Scenario: Requirement edited directly before its first change

- **WHEN** a requirement was added when its spec was created, edited directly later, and then modified by an archived change
- **THEN** version 1 is the text it was added with, version 2 the edited text, version 3 the archived change's text

### Requirement: `SP-RV-0051` The requirement page shows its sections as tabs

The requirement page SHALL show its side panel as the tabs Requirement (text or comparison, decision drafts above it), Discussions (threads, the selected thread, a new discussion's draft), Versions (versions, the selected version) and Open changes (`SP-RV-0045`). Selecting a thread or version SHALL open its tab and show it in its list; selecting it again SHALL close it. Requirements naming the page's side panel or sections SHALL apply to these tabs.

#### Scenario: Open a thread from its marker

- **WHEN** a member on the Requirement tab selects the numbered marker of a quoted passage
- **THEN** the Discussions tab is selected and shows that thread, and the URL contains its `thread` reference

#### Scenario: Request a change while reading

- **WHEN** a member chooses Request change and selects a sentence of the text
- **THEN** the draft shows above the text on the Requirement tab with that sentence quoted

#### Scenario: Return to the list

- **WHEN** a member reading a thread in the Discussions tab selects that thread's row again
- **THEN** the thread closes, its reference leaves the URL, and the tab lists the requirement's threads

### Requirement: `SP-RV-0052` Members can assign a change's requester

Only an administrator SHALL be able to set, change or clear the requester of an open, PR or archived change, to an enabled, active member of the project. The requester SHALL be kept per project and change name, independent of source revision, and SHALL record who last set it and when. Reads SHALL return the requester to anyone who can read the project.

A change with no assigned requester SHALL read as requested by the requester of the change request linked to it through a proposal (`SP-K-0022`). Where several change requests are linked, the one with the lowest number SHALL decide. The requester of a change request recorded on another member's behalf (`SP-C-0016`) is the member it was recorded for. This requester SHALL be read through the link and SHALL NOT be stored, so it follows the link and records no one as having set it. An assigned requester SHALL always take precedence, and clearing it SHALL return the change to the requester its linked change request gives, or to none where it has no link.

#### Scenario: Assign a requester to a PR change
- **WHEN** an administrator sets a member as requester of a change shown from a PR
- **THEN** the change reads "Requested by <teammate>" in the PR source, on the default branch and after archiving, with who set it

#### Scenario: Change or clear the requester
- **WHEN** an administrator replaces or clears a change's requester
- **THEN** the new requester, or none, is returned and the previous assignment remains in the audit history

#### Scenario: Invalid requester or caller
- **WHEN** the requester is unknown, disabled or not an active member, the change name is invalid, or the caller is not an administrator
- **THEN** 400 with the errors[] problem shape is returned for an invalid requester or name without revealing whether the account exists, members who are not administrators receive 403, non-members the project's non-disclosing 404, and nothing is stored

#### Scenario: Retry an assignment
- **WHEN** the same assignment is retried with the same idempotency key, or different content is sent under that key
- **THEN** the stored result is returned without another history entry, or 409 is returned

#### Scenario: Assign a requester to an archived change
- **WHEN** an administrator sets a member as requester on the overview of archived change `2026-09-01-add-profile`
- **THEN** the requester is saved for change `add-profile` and the change reads "Requested by <teammate>"

#### Scenario: A linked change takes its change request's requester
- **GIVEN** change `demo` has no assigned requester and was proposed for change request `CR-0003`, requested by Dana
- **WHEN** a member reads the requesters of the project
- **THEN** `demo` reads as requested by Dana, names `CR-0003` as the source, and shows no one as having set it

#### Scenario: An assigned requester wins
- **GIVEN** change `demo` is linked to `CR-0003`, requested by Dana, and an administrator has assigned Eli
- **WHEN** a member reads the requesters of the project
- **THEN** `demo` reads as requested by Eli, with who set it

#### Scenario: Clearing falls back to the link
- **WHEN** an administrator clears the assigned requester of change `demo`, which is linked to `CR-0003` requested by Dana
- **THEN** `demo` reads as requested by Dana, and the assignment remains in the audit history

#### Scenario: The oldest linked change request decides
- **GIVEN** change `demo` has no assigned requester and is linked to `CR-0007`, requested by Eli, and to `CR-0003`, requested by Dana
- **WHEN** a member reads the requesters of the project
- **THEN** `demo` reads as requested by Dana

#### Scenario: A request recorded on someone's behalf
- **GIVEN** change `demo` is linked to `CR-0003`, which Eli recorded on Dana's behalf
- **WHEN** a member reads the requesters of the project
- **THEN** `demo` reads as requested by Dana

#### Scenario: No link and no assignment
- **WHEN** a member reads the requesters of the project and change `demo` has neither an assigned requester nor a linked change request
- **THEN** `demo` has no requester, and an administrator can assign one

### Requirement: `SP-RV-0053` Workspace shows and filters changes by requester

The change overview SHALL show the requester and let administrators pick, change or clear it with a project-member search; other members see it read-only. Where the requester comes from a linked change request (`SP-RV-0052`), the overview SHALL say so and name that change request. The changes navigator and list SHALL show each change's requester, assigned or derived alike. The navigator SHALL offer a requester filter with "Anyone", "Me" and each requester, which SHALL also filter the change list; the change list SHALL NOT show a second filter.

#### Scenario: Pick a requester on the change overview
- **WHEN** an administrator searches for a member on the change overview and chooses them by keyboard or pointer
- **THEN** the overview reads "Requested by <member>" and the navigator shows it without a reload
- **AND** a member who is not an administrator sees the requester without the picker

#### Scenario: Filter changes by requester
- **WHEN** a member chooses "Me" or a requester in the changes filter
- **THEN** only changes with that requester are listed in the navigator and the change list, with a count, and an empty result says no change matches
- **AND** the change list shows no requester filter of its own

#### Scenario: Requester cannot be loaded or saved
- **WHEN** reading or saving requesters fails
- **THEN** the changes still list without requesters, and the failure is announced with Retry

#### Scenario: A derived requester is shown with its source
- **GIVEN** change `demo` has no assigned requester and is linked to `CR-0003`, requested by Dana
- **WHEN** a member opens the overview of `demo`
- **THEN** it reads "Requested by Dana" and names `CR-0003` as the source, and the navigator shows Dana without a source
- **AND** choosing Dana in the requester filter lists `demo`

### Requirement: `SP-RV-0055` The spec overview shows its sections as the requirement page does

The overview of a baseline spec SHALL show the tabs Purpose, Discussions, Versions and Open changes, in that order, each tab after Purpose with its count. Discussions SHALL list the spec's threads as on the requirement page's Discussions tab (`SP-RV-0051`), each card also naming its requirement by ID, or by title when it has none: open and addressed threads first, resolved threads behind a toggle that shows their number. The count SHALL be the number of unresolved threads. Selecting a thread SHALL open its requirement's page on the Discussions tab with that thread selected. The Discussions tab SHALL NOT start a discussion. A thread loading failure SHALL offer retry. Versions SHALL show the current baseline and the archived changes that touched the spec, newest first, in the shared versions panel; selecting one SHALL open that archived change. Versions SHALL start at 1: the Versions count of the spec overview, and the Versions column of the project overview's spec rows, SHALL count the current baseline plus each archived change that touched the spec, as the requirement page counts its versions; a domain row SHALL sum its specs. Open changes SHALL list the open changes touching the spec, each with its pull request number when it has one and its review status; selecting one SHALL open that change. Empty tabs SHALL say so. Names and messages SHALL be rendered as text.

#### Scenario: Tabs mirror the requirement page

- **WHEN** a member opens a baseline spec with two unresolved threads, one archived change and one open change
- **THEN** the tabs read Purpose, Discussions 2, Versions 2 and Open changes 1, in that order

#### Scenario: Open a spec discussion

- **WHEN** a member selects a thread card on `SP-RV-0012` in the spec's Discussions tab
- **THEN** the requirement page of `SP-RV-0012` opens on its Discussions tab with that thread selected

#### Scenario: Resolved threads stay behind a toggle

- **WHEN** a spec has one open and one resolved thread
- **THEN** the Discussions tab lists the open thread and a "1 resolved" toggle, and selecting the toggle also lists the resolved thread

#### Scenario: No discussions

- **WHEN** no requirement of the spec has a thread
- **THEN** the Discussions tab says "No discussions." and offers no way to start one

#### Scenario: A spec without archived changes is version 1

- **WHEN** a baseline spec has no archived change and another spec in its domain has one
- **THEN** the spec overview tab reads Versions 1, the project overview rows show 1 and 2, and the domain row shows 3

#### Scenario: Open an archived version

- **WHEN** a member selects an archived change in the Versions tab
- **THEN** that archived change opens

#### Scenario: Open change shows its pull request

- **WHEN** an open change touching the spec comes from pull request 42
- **THEN** its row in the Open changes tab shows "PR #42" and its review status

### Requirement: `SP-RV-0015` My reviews lists messages that mention the signed-in person

The authenticated My reviews page at `/reviews` SHALL list saved messages mentioning the current caller across projects and source scopes they can currently read. It SHALL show one entry per message, newest first with deterministic ties, including author, time, excerpt, project, change, requirement and discussion link. Recipient identity SHALL come from authentication, not a supplied user selector. Mentioning oneself SHALL be allowed.

#### Scenario: View mentions across projects
- **WHEN** a person opens My reviews after teammates mentioned them in two accessible projects
- **THEN** both messages appear, with their author, time, excerpt and source context
- **AND** mentions of other people are absent and repeated references within one message appear as a single entry

#### Scenario: Page through a long list
- **WHEN** the caller has more matching messages than one requested page contains
- **THEN** deterministic newest-first paging exposes all accessible matches without duplicate entries or leaks from other recipients
- **AND** access filtering is applied before page content and counts are exposed

#### Scenario: Revoked access or unavailable source
- **WHEN** the caller loses project read access after membership removal, a project is deleted, or the mentioned source becomes archived or otherwise unreadable
- **THEN** the message and its content are omitted from subsequent inbox reads
- **AND** a direct attempt to open an inaccessible target returns the same non-disclosing unavailable response as an unknown target

#### Scenario: Resolve a thread or rename a recipient
- **WHEN** a mentioned thread is resolved or the mentioned person changes their username
- **THEN** its existing message entry remains visible while the source remains readable and still belongs only to the same stable subject
- **AND** its current thread status is displayed; the entry does not imply an unfinished review assignment

#### Scenario: Start with existing messages
- **WHEN** the mentions feature is deployed over messages written before it was introduced
- **THEN** those messages are unchanged and do not create retroactive entries

### Requirement: `SP-RV-0016` Mention entries open their discussion in context

Selecting a mention SHALL open its project, baseline or PR source, change and requirement with the corresponding discussion expanded and the mentioned message identified. Navigation SHALL preserve source identity and recheck access. My reviews SHALL provide accessible loading, empty, retry and expired-session states, ignore obsolete responses, and work with keyboard navigation and either workspace menu state.

#### Scenario: Open a mention in a PR discussion
- **WHEN** a person selects a message from one of two PRs containing the same change path
- **THEN** the correct PR source, requirement, thread and message are opened without falling back to the baseline or other PR
- **AND** reloading the link or returning through browser history preserves its source and discussion target

#### Scenario: Requirement changed after mention
- **WHEN** the current readable source revision has changed or removed the mentioned requirement
- **THEN** the link opens the existing thread using its retained requirement context with an outdated indication, or reports that the target is unavailable if no readable thread context remains
- **AND** it never silently substitutes a different requirement or grants historical write eligibility

#### Scenario: No mentions or failed loading
- **WHEN** a successful inbox read returns no messages, or the read fails
- **THEN** the page shows an explicit no-mentions state for an empty result, or an announced error with Retry for failure
- **AND** failure is not presented as an empty inbox

#### Scenario: Session expires or user leaves
- **WHEN** authentication expires or an inbox response finishes after navigation away or a session change
- **THEN** existing sign-in handling applies and obsolete results cannot populate another view or person's inbox

#### Scenario: Use the inbox accessibly
- **WHEN** a person navigates My reviews by keyboard or assistive technology at a narrow width or with either menu state
- **THEN** entries have labelled discussion links, loading and errors are announced, content wraps without horizontal overflow, and text conveys status without relying on color

### Requirement: `SP-RV-0054` My reviews lists the caller's own change requests

My reviews SHALL also list each change request whose requester is the current caller, as one entry on its opening message labelled as the caller's own request, under the same access, ordering, paging, status and outdated rules as mentions. A message that is both the caller's own request and a mention of the caller SHALL appear once, as their own request. Requests entered by the caller for another requester SHALL NOT be listed as the caller's own.

#### Scenario: Own change request appears
- **WHEN** a member records CHANGES_REQUESTED on a requirement without naming another requester and then opens My reviews
- **THEN** the request is listed as "You requested a change", with time, reason excerpt, source context, thread status and a link to the change request

#### Scenario: Own request that also mentions the caller
- **WHEN** the opening message of the caller's own change request mentions the caller
- **THEN** My reviews shows one entry for that message, as the caller's own request

#### Scenario: Request entered for a teammate
- **WHEN** the caller records a change request naming a teammate as requester
- **THEN** the caller's My reviews does not list it as their own request, and the teammate's My reviews lists it as raised on their behalf

#### Scenario: Existing and imported requests
- **WHEN** the caller is the requester of change requests opened before this change or by a decision import
- **THEN** those requests are listed without any action by the caller

#### Scenario: Resolved request or lost access
- **WHEN** the caller's own request is resolved, or the caller loses read access to its source
- **THEN** a resolved request stays listed with its current status, and an unreadable one is omitted before page content and counts are exposed

### Requirement: `SP-RV-0056` My reviews lists change requests on the caller's changes

My reviews SHALL also list each change request on a requirement of a change whose current requester (`SP-RV-0052`), assigned or derived from a linked change request, is the caller, as one entry on its opening message labelled as a request on the caller's change, under the same access, ordering, paging, status and outdated rules as mentions. A message SHALL be listed once, with the first reason that applies: the caller's own request (`SP-RV-0054`), a request on the caller's behalf (`SP-C-0016`), a request on the caller's change, then a mention. My reviews SHALL offer an "On my changes" filter for these entries.

#### Scenario: Change request on my change
- **WHEN** a reviewer requests a change on a requirement of change `demo`, whose requester is the caller
- **THEN** My reviews lists it as "<reviewer> requested a change on your change", with time, reason excerpt, source context, thread status and a link to the change request, and the "On my changes" filter shows it

#### Scenario: Requester reassigned or cleared
- **WHEN** an administrator assigns change `demo` to another member or clears its requester
- **THEN** the caller's My reviews no longer lists its change requests, and the new requester's My reviews does

#### Scenario: Message with several reasons
- **WHEN** the caller requests a change on their own change, and a reviewer's change request on the caller's change mentions the caller
- **THEN** the first is listed once as the caller's own request and the second once as a request on the caller's change

#### Scenario: Discussions and baseline requests
- **WHEN** a reviewer starts a discussion on a requirement of the caller's change, or requests a change on a baseline spec requirement
- **THEN** neither is listed as a request on the caller's change

#### Scenario: A derived requester sees requests on the change
- **GIVEN** change `demo` has no assigned requester and is linked to `CR-0003`, requested by the caller
- **WHEN** a reviewer requests a change on a requirement of `demo`
- **THEN** My reviews lists it once for the caller as a request on their change, and the "On my changes" filter shows it

### Requirement: `SP-RV-0034` Carry forward decisions that were already imported

With `carryForward`, an `ALREADY_IMPORTED` record whose imported decision is on text other than the current text SHALL join the `SP-RV-0032` selection. If it is newest, one copy of that decision SHALL be written on the current text, marked carried forward from the imported decision's hash. The imported decision SHALL stay unchanged. No second thread SHALL open. A copy SHALL be written at most once per record.

#### Scenario: Carry forward an earlier import

- **WHEN** an administrator commits with `carryForward` an export whose newest record for a requirement was imported before on earlier wording
- **THEN** the record is `IMPORTED` and carried forward, the requirement's current outcome is that decision, and the earlier imported event stays in the audit trail on earlier content

#### Scenario: Preview an earlier import

- **WHEN** an administrator previews that export with `carryForward`
- **THEN** the record is `ALREADY_IMPORTED`, marked carried forward, and nothing is written

#### Scenario: Earlier import on current wording

- **WHEN** the newest record's imported decision is on the current text
- **THEN** it is `ALREADY_IMPORTED`, not carried forward, and nothing is written

#### Scenario: Run the carry forward again

- **WHEN** the same export is committed with `carryForward` a second time
- **THEN** the record is `ALREADY_IMPORTED` without carried forward, and no further decision is written

#### Scenario: Carried-forward earlier change request

- **WHEN** the carried record is a change request whose thread was opened at its first import
- **THEN** no new thread is opened and the existing thread stays outdated on the reviewed text

#### Scenario: Specmorrow decision wins over an earlier import

- **WHEN** a member decided the current text after the record's original time
- **THEN** the record stays `ALREADY_IMPORTED` without carried forward, and nothing is written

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

### Requirement: `SP-RV-0060` A change's requirement list separates its requirements
The requirement list of a change SHALL show each delta requirement as a distinct row: a leading column with its requirement ID and operation label (Added, Modified, Removed or Renamed), and a leading edge in the operation's colour, with renamed using a neutral colour. The operation SHALL always be given as text, so colour is never the only signal. Requirements SHALL be grouped under a band per delta spec that names the spec and says how many requirements it holds.

#### Scenario: Rows show their ID and operation
- **WHEN** a member opens a change that modifies `SP-RV-0015` and adds `SP-C-0014`
- **THEN** the row of `SP-RV-0015` leads with "SP-RV-0015" and "Modified" and has the modified edge
- **AND** the row of `SP-C-0014` leads with "SP-C-0014" and "Added" and has the added edge

#### Scenario: Spec bands count their requirements
- **WHEN** a change touches two requirements in the `review` spec and one in the `account` spec
- **THEN** the list shows a `review` band reading "2 requirements" and an `account` band reading "1 requirement"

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

### Requirement: `SP-RV-0004` PR decisions remain scoped to their source

The system SHALL let authorized project members inspect and record decisions on saved active PR change requirements using existing outcomes, validation, idempotency and summary rules. A PR anchor SHALL include project, repository, PR identity, normalized path, exact requirement heading and section content hash. Separate PRs and baseline sources SHALL NOT share decisions by inferred path/content equality. Unchanged requirement sections within one PR SHALL retain outcomes across head revisions; changed sections SHALL become pending while retaining prior events. Current decisions SHALL require the latest successfully imported open PR revision; obsolete, closed/merged or disconnected-source revisions SHALL remain readable but reject writes with non-disclosing 404. Eligibility SHALL reflect the last successful observed GitHub state, identified by its synchronization time.

#### Scenario: Two PRs contain identical requirements
- **WHEN** a member approves an anchor in one PR whose path and content also exist in another PR and main
- **THEN** only that PR's outcome changes and the other source outcomes remain independent

#### Scenario: A PR head changes
- **WHEN** a new imported head changes one requirement section and leaves another unchanged
- **THEN** the changed requirement becomes pending, the unchanged requirement retains its outcome, and old events remain available

#### Scenario: Historical revision receives a decision request
- **WHEN** a member submits an outcome for an obsolete revision, a PR observed as closed or merged, or a disconnected source
- **THEN** the write returns non-disclosing 404 without adding an event and authorized historical reads remain available
