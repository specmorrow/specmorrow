# Tasks

## 1. Read the requester through the link (SP-RV-0052)

- [ ] 1.1 In `ChangeRequesterQueryService`, return for each change the assigned requester or, when none, the requester of the lowest-numbered linked change request, from one query per project. Add the optional change-request number to `ChangeRequesterDto` in `openapi/` and regenerate. Verify with `src/itest` tests on the requesters listing for every SP-RV-0052 scenario: derived from one link, assigned beats derived, clearing falls back, oldest of several, no link and no assignment, a request recorded on another member's behalf. Run `./gradlew check` and `./gradlew integrationTest`.

## 2. Show and filter it (SP-RV-0053)

- [ ] 2.1 In the change overview, show "Requested by <member>" with the change request as a link when derived, and keep the picker for administrators. Verify with component tests for the derived and assigned cases and for a failed load. Run `npm test` and `npm run build`.
- [ ] 2.2 Make the navigator, the changes list and the requester filter ("Anyone", "Me", each requester) use derived requesters. Verify with component tests that a derived requester is listed, counted and filtered.

## 3. My reviews (SP-RV-0056)

- [ ] 3.1 Count a derived requester as the current requester in the "On my changes" entries. Verify with an `src/itest` test that the requester of a linked change request sees a reviewer's request on that change, once, and that an assigned requester replaces the derived one.

## 4. Close

- [ ] 4.1 Add a changelog entry under `## Unreleased`, run `openspec validate derive-requester-from-change-request`, and archive the change after verification.
