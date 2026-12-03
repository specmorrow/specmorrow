## Context

`PullRequestImportService.fetch` lists the open PRs, reads each PR's changed files, fetches all candidate heads into the Git cache in one call, reads and re-verifies each head, then re-requests every PR from the previous collection that is no longer open. Any `InvalidOpenSpecImportException` or `GitHubClientException` along the way fails the whole sync, and `SP-O-0005` specified that.

Applicable ADRs: sp-025 and sp-029 (token use), sp-026 (discovery), sp-034 (review submission), sp-035 rule 7 (scoped tokens, proposed), sp-015 (contract first), sp-001/sp-003 (tests).

## Decisions

**Isolation boundary.** Per PR: the changed-file listing, the head fetch, reading the head and re-verifying it. A failure there (`InvalidOpenSpecImportException`, or `GitHubClientException` such as a missing head ref) records an error for that PR. Listing the open PRs, rate limits, transient errors and the time budget still fail the whole sync, because they are not about one PR. The budget check also throws `InvalidOpenSpecImportException`, so the handler re-runs the deadline check before recording a PR error, and an expired budget still ends the sync.

**What a failed PR shows.** Its last saved entry with `error` set, so reviews of the saved head keep working. A PR without a saved entry is listed with its metadata, no files and the error. Errored entries are not saved as revisions, so a later successful import at the same head is stored. The frontend reviews only PRs that have files.

**Batch fetch fallback.** All heads are fetched in one Git call. If it fails with `GitHubClientException`, each head is fetched alone so only the failing PR is marked. A cache size limit still fails the sync.

**Closed PRs.** A PR from the previous collection that is no longer listed as open is requested once. Its final state is saved; on later syncs an entry that is already `CLOSED` or `MERGED` is carried over without a request. A reopened PR is listed as open again and imported normally.

**Rate limits.** 429, and 403 with `X-RateLimit-Remaining: 0` or a `Retry-After` header, become `GitHubRateLimitException`. Feign's default error decoder turns any response with `Retry-After` into a `RetryableException` that keeps the parsed time in `retryAfter()` but has no response headers, so the retry time is read from there first, then from the header.

**Scoped tokens.** `token(appId, installationId, repository, purpose)` sends `repositories: [name]` and the purpose's permissions. Names, not `repository_ids`: connecting a repository needs a token before its ID is known, and every caller has the name.

| Purpose | Permissions | Used by |
| --- | --- | --- |
| `READ_CONTENTS` | `contents: read` | repository verification, Git fetch |
| `READ_PULL_REQUESTS` | `pull_requests: read` | PR discovery |
| `REVIEW_PULL_REQUESTS` | `pull_requests: write` | review submission |

When an installation lacks a requested permission, GitHub refuses the token with 422. Review submission already treats 422 as refused; discovery reports it as a missing App permission.

No token cache: tokens were never cached, and one token per sync is well within GitHub's limits.

## Risks / Trade-offs

- An installation that has not accepted `Pull requests: read` now fails at token creation (422) instead of at the first PR call. The message names the missing permission.
- A PR that stays broken keeps its error and its old version until it is fixed or closed.
