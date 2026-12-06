# Proposal

## Why

Releases currently require a maintainer to run `./gradlew release` locally. A successful merge to `main` already builds and publishes the moving image, but it does not create a version tag or a GitHub Release. Operators need a predictable versioned image and release record for each successful merge.

## What Changes

- Check that each pull request includes a new version and matching changelog section.
- After a successful main build and moving-image publish, tag the tested merge commit and publish its versioned image.
- Create a GitHub Release after the versioned image succeeds.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `service-distribution`: Automate versioned release publication after a successful main build.

## Impact

- `.github/workflows/build.yml`, `.github/workflows/main.yml`, `.github/workflows/publish.yml`, `README.md`, and `CHANGELOG.md`.
- No repository secret or protected-main bypass is required; release metadata moves into the reviewed pull request.
- ADRs sp-022 and sp-036 govern version pinning and image publication; a new release-convention ADR records the automation.
