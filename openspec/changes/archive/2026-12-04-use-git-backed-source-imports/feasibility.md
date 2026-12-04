# Feasibility notes

## 1.1 ADRs and caller map (2026-10-16)

ADRs read for this change: sp-025 and sp-028 (amendment targets). The other ADRs in design.md still apply unchanged to the implementation tasks.

REST source acquisition to replace (`GitHubFeignClient`):

| Method | Caller | Replace? |
|---|---|---|
| `getCommit`, `getTree`, `getBlob` | `OpenSpecImportService:61,68,119` | Yes (task 3.1) |
| `listPathCommits`, `getContents` | `OpenSpecPriorSpecImportService:159,176` | Yes (task 3.3) |
| `listPullRequestFiles` | `PullRequestImportService:100` (finds changed change directories) | Open: it is PR metadata. Git diff of base...head could replace it. Default: keep it. |
| `listPullRequests`, `getPullRequest` | `PullRequestImportService:47,123` | No (metadata) |
| `listCommits` | `GitHubRepositoryReadService:49` (resolves head SHA) | No (verification) |
| `createInstallationToken`, `getRepositoryInstallation`, `getRepository` | token/connect services | No |

Time-limiter entries for removed methods live in `src/main/resources/application-feign.yaml` and must be removed with them (task 3.5).

Import service callers: `OpenSpecSnapshotMutationService`, `GitHubRepositoryBindingMutationService`, `PullRequestMutationService`, `OpenSpecSnapshotPersistenceService`, `PullRequestMapper`. Tests: `OpenSpecImportServiceTest`, `OpenSpecPriorSpecImportServiceTest`, `PullRequestImportServiceTest`, `src/itest/.../PullRequestSchedulingTest`. WireMock fixtures are in `wiremock/`.

Findings:

- The 30/100 discrepancy is already resolved. sp-028, the `store-archived-prior-specs` design and spec, and `OpenSpecPriorSpecImportService.MAX_ARCHIVES_PER_SYNC` all use 100 archives and 20 seconds.
- The repository has no backend runtime image or deployment manifest. It has only `compose.yaml` for dependencies. No place exists in this repository to pin a runtime Git package (sp-022) or to enforce a filesystem quota. Task 1.3 needs the deployment owner.
- Local Git: 2.54.0 (Apple Git-157). That is a development machine only, not a pinned runtime.

## 1.2 Partial benchmark: a private specification repository (2026-10-16)

This benchmark used the developer's `gh` credential, not the App token, on a local Mac. The clone was deleted afterwards. The REST baseline and the monorepo have not been measured yet.

- Cold bare clone: 8.6 s. Pack 68.4 MiB, disk 82 MB. 776 commits, 10,825 objects.
- Warm no-op fetch: 1.4 s.
- HEAD: 612 files. 559 are under `openspec/` (6.0 MB in total, largest file 134 KB).
- History: finding the introducing commit and parent tree for all 71 archives took 2.4 s locally. The 20 s budget is 8x that.
- Reading all OpenSpec blobs at HEAD: under 0.1 s.
- Most of the cache bytes are history outside `openspec/`.

Candidate limits, roughly 3x headroom: 256 MiB per cache, 60 s fetch deadline, 2 concurrent fetches, 7 days idle retention. Keep 100 archives and 20 s. The aggregate limit depends on the number of bound repositories and is not agreed.
