# Proposal

## Why

My reviews lists messages that mention you and change requests raised on your behalf, but not change requests you raised yourself. To follow up on your own requests you have to find each change again in the navigator, although you are the one who must resolve or reopen them.

## What Changes

- My reviews also lists every change request whose requester is the signed-in person, one entry per request, on its opening message.
- Such an entry reads "You requested a change", next to the existing "mentioned you" and "requested a change on your behalf" entries.
- A message that both opens your own request and mentions you appears once, as your request.
- The same access, paging, ordering, status and outdated rules as mentions apply; resolved requests stay listed with their status.
- Existing change requests appear without a data migration, including those opened by a decision import.
- The page subtitle and empty state describe the wider content.
- No change for discussions you started, or for requests you entered on someone else's behalf (they are listed for that member).

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `review`: My reviews lists the caller's own change requests (SP-RV-0054).

## Impact

- OpenAPI: `ReviewMentionDto.reason` gains `OWN_REQUEST`.
- Review module: `ReviewMentionQueryService` and a repository query for the caller's change-request openings.
- Frontend: My reviews entry label, subtitle and empty state.
- Depends on `add-review-mentions` (SP-RV-0015, SP-RV-0016); archive that change first.
