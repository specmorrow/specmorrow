# Verification

## Agreement (task 1.1)

- 2026-10-23: the user confirmed the proposal scope. Mentions show on the My reviews page at `/reviews`, and the full proposal is in scope.
- Recipient selection is explicit: only people chosen from the suggestions are saved. Typed `@text` stays plain text.
- ADRs read before implementation:
  - Accepted: sp-001 to sp-025 and sp-027 to sp-031, sp-033.
  - Proposed and treated as review gates, not authority: sp-026 and sp-032.
- PR-discovery prerequisite (`discover-github-change-prs`): its separate browser, ADR and spec-sync gates are still open. They are not closed by this change.

## Contract (task 1.2)

- New operations:
  - `searchProjectMentionRecipients`: `POST /api/projects/{ref}/mention-recipients/search`. The prefix is in the body, as sp-019 requires.
  - `listMyReviewMentions`: `GET /api/review-mentions`, with `x-spring-paginated`.
- The paged response schema `ReviewMentionPage` maps to Spring Data `Page` through `schemaMappings` in `openapi-generator-config.yaml`. `PagingJacksonHttpMessageConverter` then adds the `X-Page`, `X-Size`, `X-Total-Count` and `X-Has-Next-Page` headers.
- Explicit `page` and `size` query parameters give the TypeScript client its paging arguments. The Spring generator folds them into `Pageable`.
- Additive, optional fields:
  - `mentions` on the discussion, reply, status and decision requests.
  - `ref` and `mentions` on `ChangeRequestMessageDto`.
- No existing request field became required. Callers that omit `mentions` keep their old behaviour.
- `./gradlew syncGeneratedOpenApi` was run. `verifyGeneratedOpenApi` passes inside `./gradlew check`.

## Scenario traceability (task 1.3)

### SP-C-0013: Members can find people to mention

| Scenario | Tests |
| --- | --- |
| Find a teammate | `SearchProjectMentionRecipientsTest` › findsTeammates |
| Find a teammate by first name | `SearchProjectMentionRecipientsTest` › findsTeammatesByFirstName |
| No matching member | `SearchProjectMentionRecipientsTest` › boundsResults (disabled, unknown and non-member accounts; more than 20 matches) |
| Nonmember or anonymous lookup | `SearchProjectMentionRecipientsTest` › refusesOutsiders (non-member, unjoined ADMIN, unknown project, anonymous, empty prefix) |
| Identity lookup fails | `SearchProjectMentionRecipientsTest` › reportsUnavailableAccounts (503) |

### SP-C-0014: Saved thread messages keep validated mention recipients

| Scenario | Tests |
| --- | --- |
| Mention a teammate in supported message kinds | `ReplyToChangeRequestThreadTest` › savesMentions; `StartDiscussionThreadTest` › mentionsInDiscussion; `UpdateChangeRequestThreadStatusTest` › mentionsInStatusNote (also checks the requester-only rule); `RecordRequirementDecisionTest` › mentionsInChangeRequest |
| Repeat or mention multiple people | `ReplyToChangeRequestThreadTest` › savesMentions |
| Invalid or stale recipient | `ReplyToChangeRequestThreadTest` › refusesInvalidMentions (unknown, disabled, non-member, wrong case, out of range, not at `@`, overlapping; the key stays unclaimed) |
| Retry a mention-bearing write | `ReplyToChangeRequestThreadTest` › replaysMentions; `RecordRequirementDecisionTest` › mentionsInChangeRequest (decision replay) |
| Preserve previous mentions | `ListMyReviewMentionsTest` › listsAcrossProjects (username change keeps the captured username and subject); `ListMyReviewMentionsTest` › followsTheSource (new revision, same entry) |
| Plain text and unsupported fields | `ReplyToChangeRequestThreadTest` › savesMentions (unselected `@bob`); `RecordRequirementDecisionTest` › mentionsInChangeRequest (APPROVED and REJECTED give 400, no decision recorded) |

### SP-C-0015: Discussion forms offer accessible username mentions

| Scenario | Tests |
| --- | --- |
| Choose a person by keyboard | `mention-field.spec.ts` › Choose a person by keyboard |
| Edit a selected mention | `mention-field.spec.ts` › Edit a selected mention; `mention-text.spec.ts` › Edit a selected mention |
| Suggestion lookup fails or is superseded | `mention-field.spec.ts` › Suggestion lookup fails or is superseded |
| View a message containing markup | `mention-text.spec.ts` › View a message containing markup; `requirement-page.spec.ts` › View a message containing markup |

### SP-RV-0015: My reviews lists messages that mention the signed-in person

| Scenario | Tests |
| --- | --- |
| View mentions across projects | `ListMyReviewMentionsTest` › listsAcrossProjects; `my-reviews-page.spec.ts` › View mentions across projects |
| Page through a long list | `ListMyReviewMentionsTest` › pagesMentions (also checks that page size is capped at 100); `my-reviews-page.spec.ts` › Page through a long list |
| Revoked access or unavailable source | `ListMyReviewMentionsTest` › hidesRevokedProjects (ADMIN still reads, per sp-027); `ListMyReviewMentionsTest` › followsTheSource (archived change omitted) |
| Resolve a thread or rename a recipient | `ListMyReviewMentionsTest` › listsAcrossProjects |
| Start with existing messages | Additive migration: existing messages get no mention rows and a NULL reference. The full `./gradlew integrationTest` run passes against the migrated schema. |

### SP-RV-0016: Mention entries open their discussion in context

| Scenario | Tests |
| --- | --- |
| Open a mention in a PR discussion | `my-reviews-page.spec.ts` › Open a mention in a PR discussion (the link carries PR, head and repository); `project-overview.spec.ts` › Open a mention from My reviews (thread restored, message marked) |
| Requirement changed after mention | `ListMyReviewMentionsTest` › followsTheSource (marked outdated). Navigation reuses the existing outdated-thread restore. |
| No mentions or failed loading | `my-reviews-page.spec.ts` › No mentions or failed loading |
| Session expires or user leaves | `my-reviews-page.spec.ts` › Session expires or user leaves |
| Use the inbox accessibly | `my-reviews-page.spec.ts` › View mentions across projects (labelled links, status as text). The browser review in task 6.2 is still open. |

## Concurrency and consistency (task 3.3)

- Membership removal and mention-bearing writes both take `PESSIMISTIC_WRITE` on the project row (`ProjectRepository.lock`).
- A write therefore either sees the removal or commits before it.
- Keycloak cannot join the database transaction. Recipient identity is checked just before the write, and a failure rolls back the claim, message, decision and mentions.

## Known limits

- `ChangeRequestThreadQueryService` reads Keycloak once per project member on each search, with no cache, as the design allows. It is marked `shortcut:`.
- `ReviewMentionQueryService` filters source readability in memory before paging, so counts never include unreadable rows. It is marked `shortcut:` for large inboxes.
- There is no PR-source inbox integration test. PR readability uses the same open-PR read as `listChangeRequestThreads`. The frontend link and restore are covered by unit tests.
- External-reviewer redaction: thread reads do not redact message bodies today, and the inbox excerpt shows the same body. It adds no new disclosure.

## Validation run (task 6.1, 2026-10-23)

- `./gradlew check` passes. This includes unit tests, ArchUnit, Modulith, Checkstyle, `verifyGeneratedOpenApi` and integration-test name coverage.
- `./gradlew integrationTest`: the full suite passed once.
  - A later re-run failed only `PullRequestSchedulingTest` › competingNodeSkips.
  - The cause: a locally running backend (dev Postgres) holds the `github-change-pr-discovery` ShedLock. This is unrelated to this change.
- Frontend: `npm test` passes, 34 files. `npm run build` passes on Node 24.
- `openspec validate add-review-mentions --strict` passes.
- Spec-convention lint applies to main specs at sync time.

## ADR compliance (scoped to this change)

| ADR | How this change complies |
| --- | --- |
| sp-001, sp-003 | Operation-named itest classes and nested display names. Requests go through helpers on `CommentApiTestClient` and `ReviewApiTestClient`. |
| sp-008 | `MentionITestFixture` holds the fixtures. WireMock stubs are written inline, with no mapping files. |
| sp-004 | Writes sit in the thread mutation service. Shared logic sits in `MessageMentionWriter`. Search and inbox are query-service methods. |
| sp-006 | The review module keeps service-side validation. Only schema-expressible bounds are in OpenAPI. |
| sp-011 | References are `internalRef` values. No ids appear on the API. |
| sp-013 | HMAC fingerprints cover `mentions`. The scope check runs before the 409. Refusals roll back the claim. |
| sp-014 | Account access goes through `AccountDirectory`, the module's exposed boundary. |
| sp-015 | The contract is changed first, and the generated output is synced. |
| sp-016, sp-020 | Changes are in `v1.10.xml`, with one DDL change per changeset, an audited entity and an explicit audit table. |
| sp-019 | The search uses POST, with the prefix in the body. Subjects never appear in URLs. |
| sp-027 | ADMIN keeps read access in the inbox. Search requires membership. |

Exceptions: none known. This is not a repository-wide audit.
