## 1. Contract

- [x] 1.1 Add optional `error` to `ChangePullRequestDto`; regenerate the Java and TypeScript clients (sp-015)

## 2. Discovery (`SP-O-0012`)

- [x] 2.1 Per-PR try blocks in `PullRequestImportService`; failed PRs keep their last entry with `error`, or are listed without files
- [x] 2.2 Fall back to one Git fetch per head when the batch fetch fails
- [x] 2.3 Carry `CLOSED` and `MERGED` entries without a GitHub request
- [x] 2.4 `PullRequestPersistenceService` saves no revision for an errored entry

## 3. GitHub calls (`SP-O-0014`, `SP-O-0015`)

- [x] 3.1 `GitHubOutboundCallService`: 403 with `Retry-After` is a rate limit; read the retry time from Feign's `RetryableException`
- [x] 3.2 `GitHubInstallationTokenService.token` takes a repository and a purpose; update its four callers
- [x] 3.3 Discovery reports a 422 token refusal as a missing App permission

## 4. Frontend

- [x] 4.1 The project overview lists per-PR import errors
- [x] 4.2 Reviews load only for open PRs that have files

## 5. Tests

- [x] 5.1 Integration: one PR too large while another publishes; a moved head keeps the last version with an error; a closed PR is requested once
- [x] 5.2 Unit: 403 and 429 with `Retry-After` through Feign's default error decoder; the token request body per purpose
- [x] 5.3 Frontend: errors shown; PRs without files not reviewed

## 6. Docs

- [x] 6.1 Move `SP-O-0012` and tasks 7.1, 7.3, 7.4 out of `approve-specs-before-implementation`; narrow `SP-O-0005`
