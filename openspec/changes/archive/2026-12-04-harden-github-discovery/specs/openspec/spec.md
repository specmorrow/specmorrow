## ADDED Requirements

### Requirement: `SP-O-0012` Discovery isolates a failing PR
When one PR cannot be imported (its file list exceeds GitHub's limit, its head moves or becomes unreadable during discovery, or its content fails validation), PR discovery SHALL record an error for that PR and SHALL still publish every other PR. The failed PR SHALL keep its last saved version, or, without one, SHALL be listed without files. Only a failure to enumerate the repository's open PRs, a rate limit, a transient GitHub failure or an exhausted time budget SHALL fail the whole discovery. A PR that is closed or merged SHALL have its final state recorded once, and SHALL NOT be requested from GitHub again on later synchronizations.

#### Scenario: One PR too large
- **WHEN** PR 80 changes more files than GitHub lists and PR 42 is a normal PR change
- **THEN** PR 42 is published, and PR 80 shows an error

#### Scenario: A moved head keeps the last version
- **WHEN** PR 42 was imported and its head ref no longer matches its metadata on the next synchronization
- **THEN** synchronization succeeds, and PR 42 keeps its saved version with an error

#### Scenario: Closed PR settled once
- **WHEN** PR 30 was closed and its final state recorded
- **THEN** later synchronizations make no GitHub request for PR 30

### Requirement: `SP-O-0014` GitHub tokens are scoped to one repository and one purpose
Each installation token SHALL be requested for the single repository it is used on and with only the permissions its purpose needs: `contents: read` to verify a repository and fetch Git content, `pull_requests: read` to discover PRs, and `pull_requests: write` to submit a review. When an installation has not granted a requested permission, the operation SHALL fail with a message that names the missing App permission.

#### Scenario: Discovery uses a read-only token
- **WHEN** PR discovery requests an installation token
- **THEN** the request names the connected repository and asks only for `pull_requests: read`

### Requirement: `SP-O-0015` Secondary rate limits defer synchronization
A GitHub response 429, or 403 with `Retry-After` or with `X-RateLimit-Remaining: 0`, SHALL be treated as a rate limit: the synchronization SHALL fail with a retry time and SHALL NOT contact GitHub for that repository before it.

#### Scenario: A secondary rate limit defers discovery
- **WHEN** GitHub answers the PR listing with 403 and `Retry-After: 3600`
- **THEN** the collection records a retry time, and a synchronization before it makes no GitHub request
