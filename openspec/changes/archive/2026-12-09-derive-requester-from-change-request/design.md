# Design

## Decisions

- **D1 Derive on read, never store.** The link already exists: a change proposal records its project, change name and change request (`change_proposal.thread_id`). The requester of a change is read through that link. Storing a copy would need a write path for a non-administrator, an exception to `SP-RV-0052`, and a way to keep it in step when a link or a thread changes.
- **D2 Assigned wins.** An administrator's assignment is a deliberate statement, so it beats the derived value. Clearing it falls back to the derived value. There is no way to show "no requester" for a linked change; that is accepted, because the link is a stronger fact than a blank.
- **D3 Oldest linked request.** A change can answer several change requests. The requester of the one with the lowest number is used. The rule is stable: a later request never changes who a change reads as requested by. Linked proposals without a change request, and links whose thread is not a change request, are ignored.
- **D4 The requester is the thread's requester.** A change request recorded on another member's behalf (`SP-C-0016`) names that member as requester, so the derived requester is that member and not who typed it in.
- **D5 No active-member check on read.** An assigned requester must be an enabled, active member when set. A derived requester is shown as recorded, even if the account has since been disabled, because it reports history.
- **D6 One query per project.** The listing of requesters returns assigned and derived requesters together. It reads the proposals of the project once and joins to threads, so the navigator does not cost a query per change.
- **D7 The response says where it comes from.** A derived entry carries the change-request number and no setter. An assigned entry carries its setter and time, as today. The overview shows the number. It is not a link yet: a link to the thread needs its path and source revision, which the response does not carry.

## Non-goals

- Setting the requester from the person who proposed the change.
- Changing who may assign a requester.
- Following a change request into a change that was not proposed through `propose_change`.

## Risks

- A requester that changes on the change request (it is immutable today, `updatable = false`) would change the derived value. If requesters ever become editable, this design reads the new value, which is the intent.
- A project with many proposals makes the one query larger. It is bounded by the number of proposals in the project; add an index on project and change name if the query plan needs one.

## ADRs checked

sp-005 (comments say why), sp-009 and sp-010 (requirement IDs and lint), sp-011 and sp-019 (no surrogate id in the API), sp-015 (OpenAPI is the source of truth), sp-020 (history stays for assignments), sp-038 (requirements state behaviour), sp-043 (resolve the referenced record before mapping), sp-044 (integration tests go through the API and roll back).
