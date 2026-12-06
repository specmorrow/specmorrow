# Verification

## 7.1 Index of the target requirements repository

A copy of the target requirements repository (104 `spec.md` files under `openspec/specs/`) was synced into a local project through the normal GitHub connection flow, in an integration-test harness against the real database. A throwaway test did this and was not kept. Timings are from one run on a developer laptop, in milliseconds.

| Step | Result |
| --- | --- |
| Sync and index of the whole baseline | 5,680 ms |
| `catalogue` | 6 ms; 104 capabilities, 1,873 requirements |
| `read_spec` on the largest capability (`uwr/quotation`, 80 requirements) | 16 ms; returned 36 of 80 requirements with `partial` set and a continuation |
| `related` on `SE-AC-0004`, depth 1 | 22 ms; 25 neighbours, not partial |
| `related` on `SE-AC-0004`, depth 2 | 59 ms; 138 neighbours, not partial, response text about 40,000 characters (budget 100,000) |
| `search_requirements` "access control scope" | 19 ms |

Findings:
- The baseline holds 1,873 requirements, all with an ID, not about 1,500 as the task text says. The proposal's figure of about 1,700 is also low. Both are estimates; the index handled the real count without change.
- `related` at depth 2 stays well within the response budget.
- The largest capability is read in parts, as designed.

## 7.2 Validation

- `openspec validate add-spec-knowledge-mcp --strict`: valid.
- `./gradlew check integrationTest`: build successful (321 integration tests).

One earlier run failed `PullRequestSchedulingTest > Should skip the scheduler proxy when another node owns the JDBC dispatch lock`. The test fails the same way on the commit before this change. Cause: the 15-minute discovery job fires on the quarter hour; a test run that ends while it is running leaves the `github-change-pr-discovery` lock in the shared itest schema held for up to 14 minutes, and the test then cannot take the lock. It passed once the lock expired. This is a pre-existing test-isolation weakness, not part of this change.
