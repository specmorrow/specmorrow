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

## 6.10 Proposal flow in Claude Code

Run against the local production-style stack (`infra/dist`) with Claude Code signed in as a project owner, on the project `brandnewday` and its test repository, after the GitHub App's Contents and Pull requests write permissions were accepted on the installation.

- `check_conflicts` on a one-requirement draft returned no findings.
- `propose_change` opened pull request 3 from branch `specmorrow/trial-mcp-proposal`. It added only `proposal.md` and `specs/mcp-trial/spec.md` under `openspec/changes/trial-mcp-proposal/`. The description names the requesting member. The App author submitted no review.
- Sending the same files again returned status `EXISTING` and the same pull request.
- After the next discovery run, `open_changes` listed the pull request with its requirement `ZZ-MT-0001`.
- Before the permission was accepted, `propose_change` answered 409 that the repository connection is not set up for proposals, and created nothing.

Two defects found and fixed during this run:
- The new GitHub calls had no resilience4j time limiter, so they got the 1 second default and failed with 504. This left an orphan branch, and the next try said the name was in use. Every GitHub client method now has a time limiter, a unit test checks this, and the branch is also removed when creating the reference fails.
- Claude Code does not register itself with Keycloak. It needs `--client-id specmorrow-mcp --callback-port 8765`, and the realm now allows `http://localhost:8765/callback` for that client. The docs say so.

The trial pull request is to be closed without merging.
