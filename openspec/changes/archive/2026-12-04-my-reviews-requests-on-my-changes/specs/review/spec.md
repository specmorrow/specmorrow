## ADDED Requirements

### Requirement: `SP-RV-0056` My reviews lists change requests on the caller's changes

My reviews SHALL also list each change request on a requirement of a change whose current requester (`SP-RV-0052`) is the caller, as one entry on its opening message labelled as a request on the caller's change, under the same access, ordering, paging, status and outdated rules as mentions. A message SHALL be listed once, with the first reason that applies: the caller's own request (`SP-RV-0054`), a request on the caller's behalf (`SP-C-0016`), a request on the caller's change, then a mention. My reviews SHALL offer an "On my changes" filter for these entries.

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
