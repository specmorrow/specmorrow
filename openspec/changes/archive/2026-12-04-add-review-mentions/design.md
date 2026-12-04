# Design

## Context

See proposal.md for motivation. `/reviews` already maps to the My reviews left-menu item in WorkspacePage, but its content is a scaffold. Discussions, change-request openings, replies and status notes are stored as ChangeRequestMessage records within the review module. Reply/status/discussion writes share ChangeRequestMessageWriter; CHANGES_REQUESTED openings are created through RequirementDecisionMutationService and ChangeRequestThreadMutationService and therefore need explicit coverage too.

ProjectMemberDto currently exposes only subject, assignment time and owner. ProjectQueryService can list memberships but cannot supply usernames. AccountQueryService.list is ADMIN-only and returns email/roles, so ordinary mention suggestions must not call or relax that endpoint. KeycloakAdminClient has an individual-user read; its full users() call is capped at 1000 and is not suitable for complete project-member resolution. ProjectAccessService is the existing access boundary. Existing messages carry author subjects/names but no public message reference in their transport contract.

## Goals / Non-Goals

**Goals:** Add durable links from a newly written thread message to selected project members and expose only the current caller's accessible messages through the existing My reviews route. Keep source identity, membership checks and replay behavior shared with existing threads.

**Non-Goals:** See proposal.md. No notification queue, outbox event, email provider, generalized notification entity or separate comment-module persistence. Resolved threads remain listed as mention history; this is not an assigned-work or unread queue.

## Decisions

### 1. Make mentions explicit selections in plain text

Use the existing textarea forms with a small shared mention-input behavior: typing @ plus a username prefix opens project-member suggestions; selecting an entry inserts @username at the caret. Display a short hint that selecting a person adds the message to their My reviews. Typed but unselected @text stays ordinary text. This avoids guessing recipients from email addresses, copied snippets or similar usernames. No rich-text editor dependency.

The optional `mentions` request array carries recipient subject plus start/end offsets in the normalized, trimmed plain-text body. Offsets are zero-based UTF-16 code units with exclusive end, matching browser string indexing; bounds cannot split a surrogate pair. Frontend normalizes before building spans. Server independently validates every span, overlap, exact @username text, current enabled recipient identity and active membership. Case and spelling must match the selected canonical username. Invalid references fail the whole write with the existing errors[] response. Editing a token drops its reference; inserting text before a token adjusts its offsets. Existing callers omit mentions and retain old behavior. Returned message mention metadata includes captured username/display name, stable recipient subject and spans for safe rendering after later account rename.

Quote, suggestion and imported text are never parsed for recipients. Only CHANGES_REQUESTED reasons create thread-message mentions; supplying mentions with APPROVED/REJECTED is invalid. Existing human message text retains its current 2000-character limit. Self-mention is permitted and uses the same path without special suppression.

### 2. Add a minimal project-scoped identity lookup

Add `POST /api/projects/{ref}/mention-recipients/search`, operationId `searchProjectMentionRecipients`, accepting a username prefix in the JSON body. Usernames must not enter URLs/logs under sp-019. Require an authenticated active project member (including an ADMIN only when they joined); include owner membership. Return only subject, username and display name. Keep account administration APIs unchanged.

The project gate resolves active membership first. A narrow account-service boundary resolves only those subjects through existing Keycloak integration, without exporting account entities or persistence internals. Filter disabled/deleted identities and prefix-match/sort canonical usernames. Search accepts 1–255 characters, returns at most 20 matches plus `hasMore`; narrowing the prefix can reach any matching member. Do not truncate the eligible membership list to the first 1000 realm users. Map upstream lookup failures to the existing problem contract rather than pretending no users matched. Request-local reuse of identity reads is sufficient initially; do not add a global cache or local account mirror.

Validate selected recipient membership/enabled identity again at write time. Reuse resolved identities within that request. Synchronize membership-removal and mention-writing transactions through the project's existing locking boundary, or add a shared project-row lock to both operations, so a completed removal cannot be followed by a newly committed mention to the removed member. Identity-provider changes cannot be made atomic with PostgreSQL; identity eligibility is checked immediately before the write, and failures roll back local state.

### 3. Persist recipient references with the message

Add a review-module mention entity using existing internal-reference/audit base classes and explicit Envers/Liquibase tables. Store message relation, recipient subject, captured username/name and spans; index recipient and message. One recipient can have multiple spans, but the inbox query groups by message and recipient. Enforce uniqueness for an individual message/recipient/span tuple in PostgreSQL. Add public message references to message DTOs for exact navigation; do not expose numeric primary keys.

Invoke one shared validation/persistence collaborator from both the common message-writer path and CHANGES_REQUESTED opening path. Persist message, mention rows, decision/thread where applicable and idempotency outcome in the same transaction. Validate shape/text/recipient before taking a new idempotency claim; authorized exact replay returns the original persisted result without re-resolving a renamed or removed recipient. Scope authorization still precedes replay; a mismatched fingerprint remains 409. Include mention arrays in the existing HMAC content fingerprint. Tests must distinguish a new invalid request from a previously successful retry after recipient changes.

This is an additive schema migration: existing messages keep no mention rows. No historical scan or inferred notifications. Use the project's soft-deletion/history rules; do not cascade hard deletes across messages or identity changes.

### 4. Query the personal inbox on the server

Add `GET /api/review-mentions`, operationId `listMyReviewMentions`, using the authenticated subject with no recipient override. Return a Spring Data Page using x-spring-paginated and the shared paging converter/headers. Default page size 20, maximum 100; order by message creation time descending then immutable public message reference descending. Do not trust client sorting to change recipient or access predicates. Show one row per matching message regardless of repeated spans.

Each row includes a public entry/message reference, author display name, creation time, bounded plain-text excerpt, project reference/name, source kind, immutable repository identity, PR number when applicable, change path, spec path, requirement heading, thread reference, current status/outdated state and readable navigation revision. Query recipient and current non-deleted accessible projects first, then apply existing thread/source readability rules before pagination and count. Do not fetch every project/thread client-side or apply authorization only after paging. ADMIN read access follows sp-027 but never permits viewing a different person's inbox. Lost membership hides rows unless ADMIN still grants project read access. Existing external-reviewer scenario redaction also applies to inbox excerpts; omit a row if its excerpt/context cannot be safely disclosed.

Archived or no-longer-readable sources are omitted; resolving a readable thread does not remove its entry. Source revisions and username changes never produce a second entry for the same saved message. A new message mentioning the person produces a new row. An inbox-read failure is unavailable, not an empty list.

### 5. Reuse comparison navigation and expose only public context

Replace WorkspacePage's reviews scaffold with a standalone My reviews page and a Mentions list, using existing panels, links/buttons, alerts, tokens and paging controls. Preserve `/reviews` menu/history and existing authentication return paths. No bell, unread badge or dismiss action.

Use `/projects/{internalRef}/changes` with validated query parameters for source repository/PR, revision, change/spec/requirement, thread and public message reference. Never put recipient/author subjects or username-search text into URLs. Reuse ProjectOverview's source and comparison selection: after authorized data loads, select the precise requirement, expand the thread and bring the message into view. Reload, sign-in return and browser history restore the selection. Do not use a source-less fallback when paths overlap between PRs. An outdated/missing requirement uses existing retained thread context where readable, otherwise a non-disclosing unavailable state. Stale selection responses cannot overwrite later navigation.

### 6. Follow existing repository decisions

Implementation must read accepted ADRs sp-001/003/008/012 (test shape, HTTP helpers, fixtures and parser properties), sp-002 (filters), sp-004/005/006/007/014/018/024 (services, validation, mapping, module and Java conventions), sp-009/010/011/015 (stable IDs/references/contracts), sp-013 (idempotency), sp-016/020/021 (schema/history/removal), sp-017/019/027 (access), sp-022/023 (dependencies/design system), and sp-025/028/029 (saved baseline/PR provenance), plus their linked decisions and service specifications before code changes. Proposed sp-026 is a prerequisite review gate, not accepted authority. No repository-wide architecture or convention change is proposed, so no new ADR is needed.

## Risks / Trade-offs

- Identity lookup grows with project membership → restrict to member subjects, bounded suggestions and request-local reuse; measure before adding caching or a directory mirror.
- Username edits, spoofed metadata and Unicode offsets → stable subjects plus server-validated exact spans; focused adversarial and property tests.
- Directory downtime → explicit lookup/write failure with transaction rollback; users may still post ordinary text without selected mentions.
- Access loss between list and open → filter every inbox read and recheck the exact target on navigation; preserve non-disclosure and external-reviewer redaction.
- Paging across differently readable source kinds → apply visibility before page boundaries/counts and test sparse pages; do not ship a misleading partially filtered Page.
- Unreviewed PR-discovery prerequisite → record its browser/ADR/spec-sync gate separately and close it before combined archive verification.

## Migration Plan

Agree this proposal, define OpenAPI operations and additive DTO fields, generate clients/server interfaces, and add timestamped PostgreSQL/Liquibase audit-aware migrations. Implement shared write integration and authorized inbox/lookup before enabling the two frontend flows. Run endpoint and persistence tests for every HTTP scenario, frontend tests/build, Gradle check/integrationTest, strict change validation and spec convention lint. Browser-review mention entry and My reviews as ordinary members and ADMIN members/nonmembers, with narrow layout and both menu states. Synchronize specs only after agreement; archive only after evidence and prerequisite gates close.

Rollback disables the new frontend surfaces and endpoints while retaining mention data; no destructive down migration or loss of existing discussions. Older clients continue omitting mentions.
