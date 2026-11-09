## ADDED Requirements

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
