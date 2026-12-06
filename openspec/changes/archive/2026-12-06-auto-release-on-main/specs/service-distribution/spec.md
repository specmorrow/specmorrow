## ADDED Requirements

### Requirement: Successful main merges produce a versioned release

Before a change can be merged to the main branch, its release version and changelog section SHALL be present and reviewable. After a successful merge, Specmorrow SHALL publish the moving application image, tag the tested source, publish an image under that version, and create a GitHub Release for the tag. Publication SHALL proceed only after the build checks succeed.

#### Scenario: A successful merge is released

- **WHEN** a change is merged to the main branch and all build checks pass
- **THEN** the moving application image is published
- **AND** the reviewed release version and changelog section are present on the tagged commit
- **AND** the image for that tag and a matching GitHub Release are published

#### Scenario: Build checks fail

- **WHEN** a change is merged to the main branch and a build check fails
- **THEN** no new version tag or GitHub Release is created for that change

#### Scenario: Release metadata is missing or reused

- **WHEN** a pull request lacks a changelog section for its version or reuses a released version
- **THEN** its build checks fail before the change can be merged

#### Scenario: Tag image publication fails

- **WHEN** a version tag exists but its image publication fails
- **THEN** no GitHub Release is created until that image is published successfully
