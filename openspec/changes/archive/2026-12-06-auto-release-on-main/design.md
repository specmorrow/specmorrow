# Design

## Context

The Gradle release plugin and JetBrains changelog plugin are already configured. `preTagCommit` stamps the `Unreleased` changelog section, the release plugin tags the version in `gradle.properties`, then commits the next version. `main.yml` currently builds and publishes the moving image. `publish.yml` publishes a versioned image on tag pushes. This repository has no bot PAT, and its main ruleset requires pull requests, so Carepool's post-merge Gradle release lifecycle cannot run here unchanged.

## Goals / Non-Goals

**Goals:** Release every successful main merge; retain both moving and versioned image tags; create a matching GitHub Release; keep the version and changelog in Git.

**Non-Goals:** Automatically choose the semantic version, draft changelog prose from commits, or deploy the image.

## Decisions

1. Keep the Gradle plugins for manual releases. Pull requests update `gradle.properties` and stamp `CHANGELOG.md` before merge. The PR build checks that the section exists and that the version tag is unused; after the first `1.8.0` release, a PR must choose a version different from its base branch.
2. After build and moving-image publication, use the built-in `GITHUB_TOKEN` to tag the tested merge commit. The main workflow builds and publishes the versioned image, then creates the GitHub Release with generated notes. A tag created by `GITHUB_TOKEN` does not start the tag-push workflow.
3. Keep `publish.yml` for externally pushed tags; its GitHub Release job runs only after its image job. Neither workflow pushes commits to protected main.
4. Leave the unrelated untracked PR versioning experiment (`version.yml` and `bump-version.sh`) outside this change.

## Risks / Trade-offs

- Contributors must choose the next version and write useful changelog entries in pull requests.
- A failed versioned-image build leaves a tag without a GitHub Release. Re-running the main release job completes it.
- The tag and image are published from each tested merge commit. Concurrent runs can race on the moving `:main` image tag, as the existing publishing workflow already can, but their version tags remain distinct.

## Migration Plan

This pull request stamps the current `1.8.0` changelog section. Its first successful main run tags that version and publishes the image and GitHub Release. Later pull requests must bump `gradle.properties` and add a matching changelog section. Re-run a failed main workflow after fixing publication; the tag push is safe to repeat for the same commit.
