## Why

The overview currently shows only changes already present on the connected repository's default branch. OpenSpec changes proposed in open GitHub pull requests remain invisible, and Refresh does not discover them.

## What Changes

- Discover open PRs, including drafts, containing changed active OpenSpec change files, and save their exact head content and PR metadata.
- Run discovery every 15 minutes using the existing JDBC-backed ShedLock infrastructure; support immediate discovery through the existing Refresh action.
- Show PR-backed change entries with PR number, title, draft state, source commit, synchronization status, and GitHub link. Keep the ten-entry overview preview and complete changes view.
- Keep baseline specifications and archived changes sourced from the default branch; retain successful PR imports and history through failures, force pushes, closure, and disconnect.
- Scope review decisions to the PR and exact requirement content so independent PRs cannot share decisions accidentally.

## Capabilities

### New Capabilities

None. The existing `openspec` and `review` capability definitions currently live in the pending `connect-github-baseline` and `add-change-decisions` changes; this proposal extends them rather than inventing another capability.

### Modified Capabilities

- `openspec`: PR discovery, immutable imports, lifecycle reconciliation, and failure-safe synchronization.
- `project`: PR-backed overview entries, provenance, combined refresh, and list/count behavior.
- `review`: PR-scoped requirement decisions and source eligibility.
- `service-scheduling`: a fifteen-minute, distributed-locked PR discovery job.

## Impact

GitHub App permissions gain Pull requests: read alongside Contents: read. Extend the existing GitHub Feign integration, OpenSpec import/persistence services, OpenAPI DTOs and generated clients, review anchors, Angular overview, and endpoint/scheduler tests. Reuse pinned ShedLock dependencies and the existing lock table; add PostgreSQL/Liquibase domain and audit tables as needed. Proposed ADR sp-026 defines PR provenance and scheduling boundaries alongside sp-025.

No GitHub writes, PR creation, merge actions, webhooks, or historical closed-PR backfill are included. Implementation depends on the current baseline, overview, and decision changes; this proposal does not archive them.
