# Proposal

## Why

A change proposed for a change request (`SP-C-0018`, `SP-K-0022`) has no requester until an administrator assigns one (`SP-RV-0052`), although Specmorrow already knows who asked: the change request names its requester, and the proposal records the link. The pull request even says "Answers change request CR-0003". The administrator retypes a fact the system holds, and until they do the change shows no requester, is missing from the requester filter and from "On my changes" in My reviews.

## What Changes

- A change with no assigned requester reads as requested by the requester of the oldest change request linked to it through a proposal. "Oldest" is the lowest change-request number.
- An assigned requester always wins. Clearing an assigned requester returns the change to the derived one, if any.
- The derived requester is not stored. It is read through the link, so it cannot go stale and needs no write path or exception to the administrator-only rule.
- The change overview says where a derived requester comes from, with a link to the change request. The navigator, the requester filter and My reviews treat a derived requester like an assigned one.
- A change linked to no change request and with no assigned requester still shows none; an administrator assigns it, as today.

Out of scope: setting the requester from who proposed the change, copying the derived requester into storage, and moving the change request's status when the pull request merges.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `review`: `SP-RV-0052` (what the requester of a change is), `SP-RV-0053` (how the workspace shows and filters it), `SP-RV-0056` (My reviews on the caller's changes).

## Impact

- **Backend:** `review` (`ChangeRequesterQueryService` reads the link through `ChangeProposalRepository`, one query per project, not per change).
- **API:** `ChangeRequesterDto` gains an optional change-request number, present only for a derived requester. No new operation. The listing of requesters returns derived ones too.
- **Frontend:** change overview, changes navigator, requester filter.
- **Data:** none. No Liquibase changeset.
- **Docs:** the ADRs checked are listed in `design.md`.
