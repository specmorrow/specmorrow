# Design

## Context

`ReviewMentionQueryService.list` builds My reviews from `ReviewMentionRepository.findReadableMessages`: live messages with a `review_mention` row for the caller in live threads of projects the caller may read, newest first. It then drops entries whose source is no longer readable, pages in memory, and sets `reason` to `REQUESTER` when the caller also has a `REQUESTER` row on that message (SP-C-0016). Every change-request thread stores `requested_by`; `entered_by` is set only when someone else recorded it. Its opening message has kind `REQUEST`. Discussion threads also fill `requested_by` (the starter), so the thread kind must be checked.

## Goals / Non-Goals

**Goals:** List the caller's own change requests in the existing inbox, labelled as their own, with no new data and no migration.

**Non-Goals:** Discussions the caller started or replied to, requests the caller entered for a teammate, open changes awaiting the caller's decision, a filter between entry kinds.

## Decisions

### 1. Read own requests from the thread, not from `review_mention`
A second repository query returns the opening `REQUEST` messages of live `CHANGE_REQUEST` threads where `requested_by = caller` and `entered_by is null`, with the same project-access predicate and order as `findReadableMessages`. This covers existing and imported requests without a backfill. Writing a `review_mention` row for self-requests was rejected: it needs a Liquibase data migration and a second write path for imports.

### 2. Merge before the readability filter
The service merges both candidate lists, removes duplicate messages, and re-sorts by `createdAt desc, internalRef desc` before the existing source check and in-memory paging. Access filtering therefore still runs before counts are exposed, and paging stays deterministic. The existing `shortcut:` comment on in-memory filtering applies unchanged.

### 3. `reason: OWN_REQUEST`
`ReviewMentionDto.reason` gains `OWN_REQUEST`. Precedence per message: `OWN_REQUEST`, then `REQUESTER`, then `MENTION`. A message cannot be both `OWN_REQUEST` and `REQUESTER`, because `REQUESTER` rows exist only when `entered_by` is set. The frontend shows "You requested a change" for `OWN_REQUEST`, and the author is the caller.

### 4. Page copy
Subtitle: "Your change requests, messages that mention you, and changes requested on your behalf, newest first." Empty state heading "Nothing to review", text naming both mentions and change requests. The loading label drops "mentions" in favour of "reviews".

## Risks / Trade-offs

- An active reviewer may have many own requests, which grows the in-memory candidate list → same limit as mentions; the existing `shortcut:` note names the upgrade path.
- Adding an enum value to a response → the only client is the generated frontend client, regenerated in this change.
- Depends on `add-review-mentions` being archived first so SP-RV-0015 is in the main `review` spec.
