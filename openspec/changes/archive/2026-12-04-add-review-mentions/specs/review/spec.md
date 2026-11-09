## ADDED Requirements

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
