# Design

## Context

`main.yml` builds, publishes the moving image, then tags the merge commit and publishes the versioned image and GitHub Release (sp-042). The version is chosen in the pull request by `version.yml`. The main ruleset requires pull requests; the `specmorrow-release-bot` app is a bypass actor with mode `always`.

## Goals / Non-Goals

**Goals:** Keep the version and changelog in Git; keep one version per merge; remove the bot commit from pull requests.

**Non-Goals:** Change how the next version is chosen (still the title's Conventional Commits type), or change image publication.

## Decisions

1. **Bump after the merge, in `main.yml`.** A `bump` job runs on each push to main unless the head commit message starts with `chore(release):`. It creates an app token with `actions/create-github-app-token`, checks out main with it, and runs `scripts/bump-version.sh "<title>" HEAD`. The script already reads the top released version from its base ref, so base `HEAD` works after a merge.
2. **Title source.** The merged pull request's title comes from `GET /repos/{repo}/commits/{sha}/pulls`, which works for squash, merge and rebase merges. A push without a pull request falls back to the commit subject.
3. **Release in the second run.** An app-token push starts workflows, unlike a `GITHUB_TOKEN` push. The release commit starts a second main run where `build`, `publish` and `release` run (they require the `chore(release):` prefix) and tag the release commit. The first run ends after `bump`.
4. **No pull-request version check.** `check-release-version.sh` and its build step go. `version.yml` goes, with the `workflow_dispatch` trigger and comment in `build.yml` that existed for it.
5. **Pinned action.** `actions/create-github-app-token@v3.4.0` (sp-022).

## Risks / Trade-offs

- **Failed build on the release commit.** The release commit stays on main without a tag. The next merge bumps from the version in `CHANGELOG.md`, so that version is skipped. Fix the build and re-run the second main run; the tag push is safe to repeat.
- **Two merges in quick succession.** The first bump's push can be rejected because main moved (the ruleset forbids non-fast-forward). Re-running that job does not help because it checks out the old commit. Shortcut: serialize with a concurrency group and accept a manual fix; revisit if it happens.
- **A leaked app key can push to main.** The key is only a repository secret, and the app has `Contents: write` on this repository only.

## Migration Plan

1. The app, its two secrets and the ruleset bypass are in place before this merges.
2. This pull request is the last one that needs a manual version. Pull request #15 holds the old bot's `chore: bump version to 1.8.1` commit; drop it from that branch, or its release becomes `1.8.2`.
3. After merge, check that the first main run pushes the release commit and the second run publishes the tag, image and GitHub Release.
