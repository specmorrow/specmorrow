# Verification

Run on 2026-12-07: `./gradlew check` (checkstyle, unit, ArchUnit and integration tests, with the frontend built), `npm test` (357 tests), `npm run build`, `npm run lint`, `openspec validate link-change-requests-to-proposals --strict`.

## Scenario to test

| Requirement | Scenario | Test |
|---|---|---|
| SP-C-0018 | A new change request gets the next number | `ListChangeRequestThreadsTest` › change request numbers › numbersInOrder |
| SP-C-0018 | Numbers are per project | `ListChangeRequestThreadsTest` › numbersPerProject |
| SP-C-0018 | A discussion has no number | `ListChangeRequestThreadsTest` › discussionHasNoNumber |
| SP-C-0018 | Existing threads are numbered in order | Not an automated test: the backfill statements of `v1.17.xml` were run on seeded rows in the dev Postgres (two projects, a discussion, out-of-order creation times) and numbered 1 to 3 and 1, with counters 3 and 1. The integration tests only start on a new database |
| SP-C-0019 | Copy the number | `change-request-thread.spec.ts` › SP-C-0019 (copy, copy fails, discussion shows none) |
| SP-C-0020 | The command names the change request | `change-request-thread.spec.ts` › SP-C-0020 The command names the change request |
| SP-C-0020 | Not offered on a closed thread | `change-request-thread.spec.ts` › SP-C-0020 Not offered on a closed thread or a discussion |
| SP-C-0020 | Not offered to someone who cannot write | `change-request-thread.spec.ts` › SP-C-0020 Not offered to someone who cannot write |
| SP-C-0021 | A proposal appears on the thread | `ProposeChangeToolTest` › links; `change-request-thread.spec.ts` › SP-C-0021 |
| SP-C-0021 | Several proposals are all listed | `change-request-thread.spec.ts` › SP-C-0021 (order and list); the repository query orders by id. No integration test opens two proposals for one thread |
| SP-K-0020 | A member reads a change request | `GetChangeRequestToolTest` › reads |
| SP-K-0020 | The number is written loosely | `GetChangeRequestToolTest` › looseNumber; `ChangeRequestNumberTest`; `ChangeRequestNumberPropertyTest` |
| SP-K-0020 | An outdated request says so | `GetChangeRequestToolTest` › outdated |
| SP-K-0023 | Unknown, unreadable and discussion look the same | `GetChangeRequestToolTest` › sameNotFound |
| SP-K-0023 | External reviewer redaction applies | `GetChangeRequestToolTest` › redactsForExternalReviewer |
| SP-K-0021 | The assistant starts from the thread | `ProposeChangeToolTest` › PromptFromChangeRequest › startsFromThread |
| SP-K-0021 | Without a number nothing changes | `ProposeChangeToolTest` › withoutNumber |
| SP-K-0022 | The pull request names the change request | `ProposeChangeToolTest` › links; `ChangeProposalServiceTest` › linksThread |
| SP-K-0022 | A repeat returns the same pull request | `ProposeChangeToolTest` › repeatAddsNothing |
| SP-K-0022 | The same content for another change request is a new proposal | `ProposeChangeToolTest` › otherChangeRequestIsNewProposal; `ChangeProposalServiceTest` › hashCountsTheNumber |
| SP-K-0022 | An unusable change request creates nothing | `ProposeChangeToolTest` › unusableChangeRequest; `ChangeProposalServiceTest` › unusable |
| SP-K-0022 | A proposal without a number is unchanged | the existing `ProposeChangeToolTest` › propose_change group, unchanged |

## Not done

- Moving a thread's status when the pull request merges or closes (design, Non-Goals).
- The `Dockerfile`-free dist stack was rebuilt from `main` earlier, not from this branch; the new tool is not in the running dist image.
