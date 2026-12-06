# Tasks

## 1. Numbers on change requests (SP-C-0018)

- [x] 1.1 Add the Liquibase changeset (next `v1.x.xml`): `number` on `change_request_thread`, the `project_change_request_counter` table, the backfill by `created_at, id`, the unique `(project_id, number)` index and the kind check. Verify `./gradlew integrationTest` starts with a database that already holds threads, and that they come out numbered `CR-0001` upward with discussions unnumbered.
- [x] 1.2 Allocate the number from the counter in the transaction that opens a `CHANGE_REQUEST` thread, and add `number` to `ChangeRequestThreadDto` in `openapi/`. Verify with the existing `ReviewApi` and `CommentApi` itests extended for the SP-C-0018 scenarios, including two projects both starting at `CR-0001`. Run `./gradlew check`.

## 2. Proposals on a thread (SP-C-0021)

- [x] 2.1 Add the nullable `change_request_id` to `change_proposal` and return `proposals` (pull request numbers, oldest first) with the thread. Verify with an itest that a thread with two linked proposals lists both and that a thread with none lists none.

## 3. MCP: read tool, prompt, link (SP-K-0020 to SP-K-0023)

- [x] 3.1 Add `ChangeRequestNumber` parsing (case, `CR-`, zero padding, digits only) and `get_change_request`, reusing `ProjectAccessService` and external-reviewer redaction. Verify with unit tests for the loose forms and rejected input, and with `GetChangeRequestToolTest` under `src/itest` for every SP-K-0020 and SP-K-0023 scenario, including the identical not-found answer for unknown, unreadable and discussion, and that nothing from the thread is logged.
- [x] 3.2 Extend `propose-change` with `changeRequest` first and `idea` second (design D5). Verify with `ProposeChangeToolTest` that the prompt with a number names `get_change_request` and holds no thread text, that it is unchanged without a number, and that a first argument that is not a number is refused with the message naming the new order.
- [x] 3.3 Extend `propose_change` with the optional number: validate before claiming, include it in the hashed content, add the line to the description, store the link. Verify with `ProposeChangeToolTest` for each SP-K-0022 scenario, including that an unusable number creates no branch and that a repeat returns the same pull request.
- [x] 3.4 Amend `docs/adr/sp-041-mcp-tool-contract.md` with rule 6 (design D10) and link it from the change. Verify against `docs/adr/template.md`.

## 4. UI (SP-C-0019, SP-C-0020, SP-C-0021)

- [x] 4.1 Show the number with a copy action on the thread card and in the side panel, and the proposed pull requests on the thread. Verify with component tests for SP-C-0019 and SP-C-0021, and `npm test` plus `npm run build`.
- [x] 4.2 Add Turn into a change proposal in a `Dialog` with the command, the copy action and the sentence for clients without prompts, shown only for an `OPEN` change request and to members who can write. Verify with component tests for the three SP-C-0020 scenarios, and `npm test` plus `npm run build`.

## 5. Docs and verification

- [x] 5.1 Update `docs/mcp.md` (the new tool, the prompt's argument order, the optional link) and the change-proposals text in `site/index.html`. Verify that every command in the docs matches the tool and prompt names.
- [x] 5.2 Run `openspec validate link-change-requests-to-proposals`, `scripts/check-spec-conventions.sh` on both deltas, `./gradlew check`, `./gradlew integrationTest`, `npm test` and `npm run build`. Verify that every scenario in both deltas maps to a test, and write the mapping in `verification.md`.

## Workflow follow-up

- Archive the change after the pull request is reviewed and merged.
