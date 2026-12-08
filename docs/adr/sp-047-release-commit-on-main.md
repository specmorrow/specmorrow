# ADR sp-047: The release commit is made on main after the merge

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-12-08

Technical Story: [release-commit-on-main](../../openspec/changes/release-commit-on-main/proposal.md)

## Context and Problem Statement

[sp-042](sp-042-automatic-main-releases.md) kept the version and changelog stamp in each pull request because nothing could push to protected main after a merge. A Version workflow pushed a bot commit to every pull request branch, re-bumped on title edits and skipped forks. A GitHub App is now installed on the repository and is a bypass actor of the main ruleset. Where should the release commit be made?

## Decision Drivers

* Keep the version and changelog in Git.
* No bot commits on pull request branches.
* Tag only a commit whose build checks passed (sp-042, sp-036).

## Considered Options

* Bump in the pull request with `GITHUB_TOKEN` (sp-042).
* Bump on main after the merge with a GitHub App token.
* Bump on main with a personal access token.

## Decision Outcome

Chosen option: "bump on main after the merge with a GitHub App token", because it removes the pull request commit and a bot app has no personal owner.

After each merge to main, CI SHALL commit `chore(release): <version>` to main, taking the bump from the merged pull request's Conventional Commits title and the entries from `## Unreleased`. CI SHALL create the token from the `RELEASE_APP_ID` and `RELEASE_APP_PRIVATE_KEY` secrets and SHALL NOT use a personal access token. The push of the release commit starts the run that builds, publishes, tags that commit and creates the GitHub Release. A commit whose message starts with `chore(release):` SHALL NOT get another release commit. Pull requests SHALL NOT change the version.

## Consequences

* Pull requests are shorter and need no version choice; the title's type decides it.
* The app is a bypass actor of the main ruleset and its key can push to main; the key lives only in the repository secrets.
* A failed build on a release commit leaves an untagged version in the changelog; the next release skips it.
* Releases run in two main runs, one per commit.

## Migration

Pull requests opened before this change may hold the old bot's `chore: bump version to X` commit. Drop it, or the release is one version higher than intended.

## Links

* Supersedes [sp-042](sp-042-automatic-main-releases.md).
* Image publication stays as in [sp-036](sp-036-backend-serves-the-spa.md); versions stay pinned under [sp-022](sp-022-full-version-pinning.md).
