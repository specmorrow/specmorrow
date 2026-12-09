# Spec Delta

## MODIFIED Requirements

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
