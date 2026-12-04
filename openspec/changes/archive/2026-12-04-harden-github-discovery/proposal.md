## Why

A review of the GitHub integration found four defects. None depends on the two-PR flow of `approve-specs-before-implementation`, so they are fixed on their own:

1. One PR that GitHub cannot list completely (3,000 files or more), or whose head moves during discovery, fails discovery for the whole repository. No other PR is updated until that PR is fixed.
2. Every closed or merged PR in the saved collection is requested from GitHub again on every synchronization, forever.
3. A 403 with `Retry-After` (GitHub's secondary rate limit) is treated as a permission failure, so Specmorrow retries at once instead of waiting. Found while testing: Feign's default error decoder drops the response headers whenever `Retry-After` is present, so even a 429 waited a fixed 60 s instead of GitHub's time.
4. Installation tokens carry every permission of the App on every repository of the installation, including the token passed to Git.

## What Changes

- Discovery imports each PR on its own. A PR that cannot be imported keeps its last saved version, gets an `error`, and the other PRs are published. Only failing to list the open PRs fails the whole discovery.
- A closed or merged PR is requested once to record its final state, then never again.
- A 403 with `Retry-After` is a rate limit.
- Tokens are requested for one repository with the minimum permissions for their purpose.
- `ChangePullRequestDto` gets an optional `error`; the project overview shows it.

## Capabilities

### Modified Capabilities

- `openspec`: adds `SP-O-0012` (moved from `approve-specs-before-implementation`), `SP-O-0014` and `SP-O-0015`.

## Impact

- `PullRequestImportService`, `PullRequestPersistenceService`, `GitHubOutboundCallService`, `GitHubInstallationTokenService` and its four callers.
- OpenAPI: `ChangePullRequestDto.error`; generated clients.
- Frontend project overview: per-PR import errors; failed PRs without a saved version are not reviewed.
- `discover-github-change-prs` (`SP-O-0005`) no longer keeps the whole collection on a single PR's failure.
- `approve-specs-before-implementation`: tasks 7.1 (isolation, closed PRs), 7.3 and 7.4 and `SP-O-0012` move here.
