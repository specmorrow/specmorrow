# Verification

## Scenario traceability

| Requirement | Scenario | Tests |
| --- | --- | --- |
| SP-RV-0054 | Own change request appears | `ListMyReviewMentionsTest` › listsOwnRequests (`reason` OWN_REQUEST, author, excerpt, requirement, thread kind and status); `my-reviews-page.spec.ts` › Own change request appears |
| SP-RV-0054 | Own request that also mentions the caller | `ListMyReviewMentionsTest` › listsOwnRequests (self-mentioning request listed once, as OWN_REQUEST, `X-Total-Count` 1) |
| SP-RV-0054 | Request entered for a teammate | `ListMyReviewMentionsTest` › listsOwnRequests (not listed for the recorder; REQUESTER for the teammate); a discussion the caller started is not listed |
| SP-RV-0054 | Existing and imported requests | `ImportDecisionsTest` › importsChangeRequestWithResponse (imported request listed as OWN_REQUEST). Existing requests are read from the thread, so no migration applies. |
| SP-RV-0054 | Resolved request or lost access | `ListMyReviewMentionsTest` › followsOwnRequests (RESOLVED kept; omitted with `X-Total-Count` 0 after removal) |

`UpdateChangeRequestThreadStatusTest` › mentionsInStatusNote now also expects the requester's own request, after the newer mention.

## Validation run (2026-10-23)

- `./gradlew check` passes.
- `./gradlew integrationTest` passes, full suite.
- Frontend on Node 22: `npm test` passes (38 files, 306 tests) and `npm run build` passes.
- `openspec validate my-reviews-own-change-requests --strict` passes.

## ADR compliance (scoped to this change)

| ADR | How this change complies |
| --- | --- |
| sp-001, sp-003, sp-008 | New tests are in the operation-named itest class `ListMyReviewMentionsTest`, with Arrange/Act/Assert and display names, and use the existing clients and fixtures. |
| sp-005 | New comments point to SP-RV-0054 and explain ordering and precedence. They do not restate the spec. |
| sp-009 | SP-RV-0054 is the next append-only `review` ID. |
| sp-014, sp-018 | The change stays inside the review module's repository and read service. |
| sp-015 | The contract changed first and the generated output was synced. |
| sp-019, sp-027 | The caller comes from authentication. Project access uses the same owner/member/administrator predicate as mentions. |
| sp-020 | The query keeps the soft-deletion `deletedAt > now` filters on message, thread and project. |

Exceptions: none known. This is not a repository-wide audit.
