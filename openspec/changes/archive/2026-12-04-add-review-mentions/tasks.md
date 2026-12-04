# Tasks

## 1. Agreement and contract

- [x] 1.1 Confirm proposal scope and recipient-selection behavior with the user; read the applicable ADRs and linked service specs listed in design.md, and record the outcome and PR-discovery prerequisite status in verification.md before implementation.
- [x] 1.2 Define searchProjectMentionRecipients, listMyReviewMentions, public message references and optional mention spans on supported requests/responses in OpenAPI; specify errors, POST search body, paging and current-caller scope; run syncGeneratedOpenApi/verifyGeneratedOpenApi and verify no existing request becomes mandatory or incompatible.
- [x] 1.3 Create verification.md mapping every SP-C-0013–0015 and SP-RV-0015–0016 scenario to named endpoint/frontend tests; verify HTTP scenarios map to operation-named src/itest classes with nested display names and named request helpers.

## 2. Project recipient lookup

- [x] 2.1 Add the project-member-scoped lookup and narrow account-service identity boundary, including owner and enabled members only, bounded prefix results/hasMore and retryable identity errors; endpoint-test ordinary member, owner, ADMIN member/nonmember, anonymous, inaccessible/missing project, disabled/nonmember exclusions, completeness beyond the old 1000-user cap and absence of email/roles in results.
- [ ] 2.2 Add exact server-side mention/span validation and request-local identity reuse; test normalized offsets, surrogate pairs, overlaps, changed usernames, out-of-project subjects, invalid spans, multiple recipients, text length and generic errors with fixtures/property checks appropriate to sp-012.

## 3. Atomic message mentions

- [x] 3.1 Add audited mention persistence and public message references with timestamped Liquibase single-DDL changesets, unique/index constraints and explicit audit tables; integration-test clean migration, unchanged historical messages, multiple spans and recipient/message query behavior.
- [x] 3.2 Integrate shared mention handling with discussion openings, replies, status notes and CHANGES_REQUESTED decision openings; endpoint-test every supported operation plus unchanged plain-text callers, unsupported decision metadata, status permissions and source boundaries; verify rollback leaves no partial decision/thread/message/mention/claim.
- [x] 3.3 Preserve scoped idempotency and membership-removal concurrency; endpoint/persistence-test exact replay without duplicates, changed references with the same key, cross-scope non-disclosure, successful replay after username/member changes and removal/write ordering; document the upstream identity-change consistency limit in verification.md.

## 4. Personal mentions read and navigation

- [ ] 4.1 Implement the paged current-subject inbox using existing source visibility/redaction before page counts, with one row per message and deterministic ordering; endpoint-test multiple projects/recipients, repeated spans, self-mentions, sparse pages, access loss, ADMIN read semantics, deleted projects, archived/unreadable sources, external-reviewer redaction, resolved/outdated threads and username changes.
- [ ] 4.2 Extend project comparison URL state to restore exact source, change, requirement, thread and public message reference; frontend-test direct loads, authentication return, refresh/history, same path in multiple PRs, outdated/missing requirements, unavailable targets and late selection responses; verify URLs never include identity subjects.

## 5. Mention composition and My reviews

- [x] 5.1 Reuse textarea/design-system patterns for project-scoped @ suggestions across the supported forms, with selection metadata and inert highlighting; frontend-test insertion at caret, token edits/offset updates, keyboard/screen-reader behavior, no-match/error/retry, unselected text and obsolete lookup responses; document behavior in the existing UI reference if a reusable component is added.
- [x] 5.2 Replace the /reviews scaffold with the personal Mentions list, source context, paging and discussion actions; frontend-test loading/empty/error/retry/session states, correct recipient/source links, resolved labels, escaped excerpts, history and obsolete session responses; verify the existing menu label and other workspace routes remain intact.

## 6. Combined verification

- [x] 6.1 Run ./gradlew check and ./gradlew integrationTest, frontend npm test/npm run build, openspec validate add-review-mentions --strict and spec-convention lint; resolve failures and record actual results plus scoped ADR compliance in verification.md.
- [ ] 6.2 Browser-review mention selection through to the recipient's My reviews and exact message navigation as ordinary members, ADMIN members/nonmembers and an external reviewer, at narrow/wide widths and both menu states; record evidence and verify permission removal immediately hides inaccessible content on reread.
- [x] 6.3 Match mention and requester searches on a first-name (name) prefix as well as the username; endpoint-test `Find a teammate by first name` and update the field hints.

## Workflow follow-up

- Synchronize the accepted comment/review deltas while preserving SP-C-0013–0015 and SP-RV-0015–0016.
- Resolve the independent PR-discovery browser/ADR/spec-sync gates before combined archive verification; do not silently mark that change complete.
- Archive after implementation, scenario evidence and required review are complete.
