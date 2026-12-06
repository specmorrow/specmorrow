# GitHub OpenSpec connections

## Configure GitHub Apps

The service reads one or more GitHub App configurations from deployment properties. Keep every private key in the deployment secret manager and provide it to the backend under the matching App ID. Do not put keys in project records or client settings.

```yaml
specmorrow:
  github:
    apps:
      - app-id: ${GITHUB_APP_ID}
        private-key: ${GITHUB_APP_PRIVATE_KEY}
      - app-id: ${SECONDARY_GITHUB_APP_ID}
        private-key: ${SECONDARY_GITHUB_APP_PRIVATE_KEY}
```

Grant each App **Contents: read-only** (read and write if you use [change proposals](#change-proposals)), **Pull requests: read and write** (see [Pull request approval](#pull-request-approval)), and install it only on repositories that Specmorrow should import. No Vault service is required by this release; use the secret facility already provided by the deployment environment. Configure a separate list entry for every App/key pair.

## Connect a project

A project owner or assigned administrator opens **Settings → Projects → Edit**, chooses one of the configured GitHub Apps, and enters the repository owner and name. The backend resolves the repository's installation for that App, verifies access, and reads the default branch at one commit SHA. It saves current specs, active changes, and archived changes before replacing an existing connection. App IDs are selected from backend configuration; installation IDs, App keys, and installation access tokens never need to be entered or shown in the browser.

The importer recognizes `openspec/specs/**/spec.md` and `specs/**/spec.md`, active Markdown under `openspec/changes/` or `changes/`, and archived Markdown under `openspec/changes/archive/`, `openspec/archive/`, `changes/archive/`, or `archive/`. Paths are stored relative to the OpenSpec root. A file is limited to 1 MiB, an import to 1,000 files and 20 MiB.

Import progress is logged with the repository, abbreviated source commit, Git tree entry count, selected file count, total bytes, and elapsed time. Credentials and file contents are never logged.

## Refresh and review versions

The project connection panel shows the default branch, latest successful commit, sync time, and current sync status. Use **Refresh OpenSpec** to fetch the branch again. Each successful commit is stored as an immutable snapshot; the snapshot list and detail API expose older versions and their exact file contents. The current API routes are:

- `GET /api/projects/{ref}/openspec/snapshots`
- `GET /api/projects/{ref}/openspec/snapshots/{commitSha}`
- `POST /api/projects/{ref}/openspec/snapshots/sync`

A repeat sync at the same commit reuses its saved snapshot. If GitHub is unavailable, access is revoked, or content fails import validation, the connection reports an error while the most recent successful snapshot remains readable. Restore App installation access or fix the repository contents, then retry. Replacing a repository is accepted only after its first snapshot succeeds; a failed replacement leaves the current repository and its snapshots intact.


## OpenSpec pull request discovery

Discovery needs **Pull requests: read** as well as **Contents: read**. No user token is needed.

Connected projects discover open PRs (including drafts) every fifteen minutes at UTC minutes 00, 15, 30, and 45. The existing `scheduling.enabled=false` disables automatic triggers while leaving manual Refresh and the JDBC lock provider usable. Refresh synchronizes the main baseline and PR collection independently; the page shows source-specific failures and last successful PR synchronization.

The dispatcher uses `github-change-pr-discovery` (one-minute minimum/fourteen-minute maximum lease), starts no new project beyond its twelve-minute budget, and resumes from its stored cursor. Each project uses `github-change-pr-sync-<binding-id>` (ten-minute lease); manual requests share that lock and return 409 when busy. Fetch cancellation and an eight-minute maximum total work budget prevent late imports being published; a dispatch near its deadline shortens the project budget to the sweep's remaining time. Database publication has a transaction timeout bounded by the remaining budget. Scheduled changes are audited as `specmorrow`, the existing background-process actor.

PR sync state records last attempt, last success, a safe error and GitHub rate-limit retry time. Rate-limited requests are deferred until Retry-After/rate-limit reset rather than immediately retried. Missing permissions, an unreadable or mismatched `refs/pull/<n>/head`, or incomplete GitHub file lists retain the last complete PR collection with an error. Review GitHub App access and retry after recovery. Polling reflects the last successful observation; it is not live GitHub state.

Baseline snapshots remain immutable and sourced from the default branch. PR revisions retain exact head files separately as an immutable serialized DTO payload; collection state is an audited generation payload. This avoids new per-file persistence/mapping machinery while retaining exact UTF-8 files and hashes. PR closure changes active membership without deleting saved revisions or creating an archive directory. Disk retention/purge remains a separate operational decision.

Integration tests use the `specmorrow_itest` PostgreSQL schema by default so fixture repository bindings cannot enter the development scheduler. An overridden integration-test datasource must also point to an isolated database or schema. All GitHub Feign operations use a 30-second per-call limit within the existing overall import deadline. Scheduled warnings identify the binding, repository and safe exception type; detailed safe failure reasons remain in PR sync state.

## Pull request approval

When every requirement of a pull request's changes is approved, the App submits one approving review on that head commit ([ADR sp-034](adr/sp-034-github-app-approves-fully-approved-prs.md)). This needs **Pull requests: read and write**; approve the updated permissions on each installation. Until then, the review is refused and logged, and everything else keeps working.

Whether the App's approval counts toward required reviews depends on the repository's branch protection, rulesets and CODEOWNERS. Specmorrow never merges, dismisses reviews or changes repository settings.

## Change proposals

The MCP tool `propose_change` opens a pull request that adds a drafted change under `openspec/changes/<name>/` ([ADR sp-041](adr/sp-041-mcp-tool-contract.md), [Using Specmorrow from Claude or Codex](mcp.md#propose-a-change)). It writes a branch `specmorrow/<name>` with one commit that only adds files, and opens the pull request against the default branch.

This needs **Contents: read and write** and **Pull requests: read and write**. Update the App's permissions, then the owner of each installation must accept the new permissions. Specmorrow requests the write permissions only for this one tool, and only for the connected repository. Until the installation accepts them, proposals for that project are refused as a configuration problem, and reading, discovery and approval keep working. `SPECMORROW_MCP_PROPOSE_ENABLED=false` switches the tool off.

The App cannot approve a pull request it opened, so Specmorrow does not try. A person with write access approves such a pull request on GitHub. Specmorrow adds no merge gate and changes no repository settings. If branch protection counts only the App's approval toward required reviews, require a person's approval for these pull requests.

## Git source cache

Source files and history come from a private bare Git cache ([ADR sp-029](adr/sp-029-git-backed-source-acquisition.md)). GitHub's REST API still issues tokens, verifies access, reports the default branch and head commit, and lists PRs.

- **Runtime:** the backend image needs native Git 2.31 or later (it uses `GIT_CONFIG_COUNT` and `--no-write-fetch-head`), pinned to an exact package version (sp-022). The backend runs `git` from `PATH`; set `specmorrow.git.executable` to override.
- **Storage:** set `SPECMORROW_GIT_CACHE_ROOT` to a private directory that only the backend user can read, and `SPECMORROW_GIT_CACHE_MAX_TOTAL_SIZE` (for example `2GB`). Startup fails without either. Each backend instance keeps its own cache; no shared volume is needed.
- **Defaults:** 60 s per Git process (`specmorrow.git.timeout`), 256 MiB per repository cache (`max-cache-size`), 2 concurrent fetches (`max-concurrent-fetches`), and 7 days idle retention (`idle-retention`). A fetch that grows past a size limit is killed, and a partial first clone is removed.
- **Layout:** one bare repository per App, installation and GitHub repository ID, under `<root>/<app-id>/<installation-id>/<repository-id>.git`. There is no working checkout. Hooks, filters, LFS, submodules and credential helpers are disabled, and only the configured origin (`https://github.com`) is allowed.
- **Credentials:** the installation token reaches Git only as an HTTP header in the child process environment. It is never written to Git config, URLs, arguments or logs.
- **Cleanup:** a daily job (03:30 UTC) removes caches idle past retention that no active binding references, and leftover temporary clones. A corrupt cache is removed when Git reports corruption; the next sync clones it again.
- **Diagnostics:** a failed Git command logs the repository ID, failure kind, exit code and Git's first error line. Paths and file contents are not returned through the API.
- **Rollback:** deploy the previous application version. The schema and saved data are unchanged, and snapshots, prior specs, PR revisions and decisions stay readable. Delete the cache directory once no new version is running.

