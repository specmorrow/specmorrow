# Proposal

## Why

Reviewers need to bring a specific teammate into a requirement discussion. An @username mention should give that person a direct entry on My reviews, so requests are discoverable without searching every project or thread.

## What Changes

- Support @username mentions in discussion openings, replies, change-request reasons and thread status notes, with project-member suggestions while typing.
- Resolve recipients to stable account subjects and save mention records atomically with the message; repeated mentions in one message produce one inbox entry per person.
- Replace the existing My reviews scaffold at `/reviews` with a personal mentions list showing the author, message excerpt, project, change and requirement, with a direct action to its discussion.
- Respect current project access and source visibility on every lookup and inbox read. Mentioning someone does not assign a review or grant project access.
- Keep existing message lengths, thread lifecycle and decision semantics. Existing messages are not backfilled.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `comment`: Member suggestions, username resolution, durable message mentions, validation and atomic/idempotent writes (SP-C-0013–0015).
- `review`: Personal My reviews mentions list and navigation to the mentioned discussion (SP-RV-0015–0016).

## Impact

Existing review-module thread/message and decision-write services, project membership access, an account-module identity lookup boundary, additive PostgreSQL/Liquibase persistence, generated OpenAPI clients/contracts, comparison discussion forms, workspace `/reviews` routing and focused frontend/endpoint tests. Reuse Angular design-system primitives and the existing Keycloak integration; no new dependencies or delivery service.

The comment capability is currently implemented within the review Java module; keep that ownership rather than introducing a second comment store. PR source behavior consumes the implemented `discover-github-change-prs` contract; its separate outstanding verification/ADR gates remain visible before archive.

## Non-goals

Email/push notifications, unread badges, mark-read/dismiss actions, review assignment, team mentions, a workspace-wide user directory, mentions in imported specification text, and mentions in approval/rejection reasons that do not create thread messages.
