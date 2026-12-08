# Proposal

## Why

Pull requests currently carry the release version and changelog stamp. The Version workflow pushes a bot commit to every pull request branch, and each pull request build checks the version. This adds a commit to each pull request, can re-bump when a title is edited, and skips forks. It exists only because nothing could push to the protected main branch after a merge.

A GitHub App (`specmorrow-release-bot`) is now installed on the repository and is a bypass actor of the main ruleset, so the release commit can be made after the merge instead.

## What Changes

- After each merge to main, a bump job reads the merged pull request's Conventional Commits title, runs `scripts/bump-version.sh`, and pushes `chore(release): <version>` to main with an app token.
- That push starts a second main run for the release commit. It builds, publishes the moving and versioned images, tags the release commit and creates the GitHub Release.
- The release commit message prefix stops the bump job from running again.
- Remove the Version workflow and the pull-request version check. Pull requests only write entries under `## Unreleased`.
- **BREAKING (operations):** the repository needs the secrets `RELEASE_APP_ID` and `RELEASE_APP_PRIVATE_KEY`, and the app as a bypass actor of the main ruleset.

ADR: new sp-047 supersedes sp-042, which forbade a release bot secret and pushing release commits to main.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `service-distribution`: The release version and changelog section are committed to main after the merge, not in the pull request.

## Impact

- `.github/workflows/main.yml`, `.github/workflows/build.yml`, `.github/workflows/version.yml` (removed), `scripts/check-release-version.sh` (removed), `README.md`, `CHANGELOG.md`, `docs/adr/`.
- A merged pull request that is not a Conventional Commits title and has no matching commit subject makes the bump job fail; the lint workflow already guards pull request titles.
