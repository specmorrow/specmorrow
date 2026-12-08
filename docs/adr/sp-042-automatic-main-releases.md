# ADR sp-042: Successful main builds cut versioned releases

* Status: superseded by [sp-047](sp-047-release-commit-on-main.md)
* Deciders: @mdasberg
* Date: 2026-12-06

Technical Story: [auto-release-on-main](../../openspec/changes/archive/2026-12-06-auto-release-on-main/proposal.md)

## Context and Problem Statement

The repository already has the Gradle release and changelog plugins, but a maintainer must run the release task locally. The main workflow publishes a moving image, while the tag workflow publishes a versioned image. How should each successful main merge produce a version tag, image and GitHub Release without a manual release command?

## Decision Drivers

* Run checks before creating a release.
* Keep the version and changelog in Git.
* Keep publishing the moving image and versioned images required by sp-036.
* Keep release metadata reviewable under the main branch's pull-request rule.

## Decision Outcome

Each pull request SHALL carry its release version and a matching changelog section. PR checks SHALL reject a reused tag or a missing changelog section. After the main build and moving-image publish pass, CI SHALL tag the tested merge commit, publish its versioned image and create the corresponding GitHub Release. CI SHALL use the built-in `GITHUB_TOKEN` and SHALL NOT push release commits to main.

The Gradle release and changelog tasks remain available for manual releases, but CI does not run the Gradle release task because its next-version commit would need permission to bypass protected main. GitHub does not start a tag-push workflow for a tag created with `GITHUB_TOKEN`, so the main workflow explicitly publishes the versioned image and GitHub Release. The tag workflow remains available for tags pushed separately.

## Consequences

* Merges create release tags and images after checks pass, without a maintainer command.
* Version and changelog changes receive pull-request review; no release bot secret or main bypass is needed.
* Contributors must choose the next version and write the changelog section in the pull request.
* The main workflow builds the versioned image itself because its tag push does not start another workflow.

## Links

* Implements the versioned-image publication in [sp-036](sp-036-backend-serves-the-spa.md).
* Preserves full version pinning under [sp-022](sp-022-full-version-pinning.md).
