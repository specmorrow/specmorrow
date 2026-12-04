## Context

`ReviewMentionQueryService.list` merges two queries, mentions of the caller and the caller's own change requests, filters them by source readability in memory, and labels each message with a reason. Change requesters are stored per project and change name in `change_requester`, one live row per change, with a null requester when cleared. A change request thread on a change has a path `changes/<name>/…`, in the baseline or a PR.

## Goals / Non-Goals

**Goals:**
- Requesters see change requests raised on their changes in My reviews.

**Non-Goals:**
- Discussions, replies or decisions other than change requests.
- Change requests on baseline specs, which have no change requester.
- Notifications outside My reviews.

## Decisions

1. **Third query, same pipeline.** `findReadableRequestsOnChanges` returns the opening `REQUEST` messages of live `CHANGE_REQUEST` threads whose path starts with `changes/<change_name>/` for a live `ChangeRequester` row of the same project with the caller as requester, under the same project-access rule as the other queries. The service adds them to the candidates, so readability, ordering, paging, status and outdated handling stay shared. Alternative: resolving requesters per thread in Java. That costs a lookup per thread for no gain.
2. **Current requester only.** The query joins the live requester row, so reassigning or clearing a change moves or removes its entries on the next read, as for revoked access.
3. **Precedence.** Own request, then on your behalf, then `MY_CHANGE`, then mention. A request the caller raised themselves on their own change stays "You requested a change"; a change request on their change that also mentions them reads as a request on their change, because it asks them to act on it.

## Risks / Trade-offs

- [Path prefix match] → Change names may contain `_`, a `like` wildcard, so the query matches the folder prefix with `locate(…) = 1` instead of `like`.
- [Larger in-memory candidate list] → Bounded by the change requests on the caller's changes; same shortcut as the existing queries.
