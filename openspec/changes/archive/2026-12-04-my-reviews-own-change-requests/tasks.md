# Tasks

## 1. Contract

- [x] 1.1 Add `OWN_REQUEST` to `ReviewMentionDto.reason` and its description (SP-RV-0054); run syncGeneratedOpenApi; `./gradlew check` passes.

## 2. Backend

- [x] 2.1 Add a repository query for opening `REQUEST` messages of live `CHANGE_REQUEST` threads with `requested_by = caller` and `entered_by is null`, using the project-access predicate and order of `findReadableMessages`.
- [x] 2.2 Merge, de-duplicate and re-sort both candidate lists in `ReviewMentionQueryService.list` before the readability filter; set `reason` with precedence OWN_REQUEST, REQUESTER, MENTION.
- [x] 2.3 Endpoint tests in `ListMyReviewMentionsTest` for every SP-RV-0054 scenario: own request listed, own request mentioning the caller listed once, request entered for a teammate not listed as own, imported request listed, resolved request kept, unreadable source omitted from content and counts, discussion started by the caller not listed.

## 3. Workspace

- [x] 3.1 My reviews shows "You requested a change" for OWN_REQUEST and the new subtitle, empty state and loading label; `my-reviews-page.spec.ts` covers the label and the empty state; `npm test` passes.

## 4. Verification

- [x] 4.1 Create verification.md mapping each SP-RV-0054 scenario to its test; run `./gradlew check`, `./gradlew integrationTest`, `npm test`, `npm run build` (Node 22) and `openspec validate my-reviews-own-change-requests --strict`; record results and ADR compliance.

## Workflow follow-up

- Archive `add-review-mentions` before archiving this change, so SP-RV-0015 exists in the main `review` spec.
