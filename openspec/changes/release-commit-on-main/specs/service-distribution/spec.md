## MODIFIED Requirements

### Requirement: Successful main merges produce a versioned release

After a change is merged to the main branch, Specmorrow SHALL commit the next release version and its changelog section to the main branch, taking the version bump from the merged pull request's Conventional Commits title and the entries from its `## Unreleased` changelog section. When the build checks succeed on that release commit, Specmorrow SHALL publish the moving application image, tag the release commit, publish an image under that version, and create a GitHub Release for the tag. Pull requests SHALL NOT need to change the version or add a changelog section.

#### Scenario: A successful merge is released

- **WHEN** a change is merged to the main branch
- **THEN** a release commit with the next version and changelog section is pushed to the main branch
- **AND** after the build checks pass on that commit, the moving application image is published
- **AND** the release commit is tagged with that version
- **AND** the image for that tag and a matching GitHub Release are published

#### Scenario: The release commit does not release again

- **WHEN** the release commit is pushed to the main branch
- **THEN** no further release commit is created for it

#### Scenario: Build checks fail

- **WHEN** the build checks fail on the release commit
- **THEN** no new version tag or GitHub Release is created for that change

#### Scenario: A pull request leaves the version alone

- **WHEN** a pull request changes neither `gradle.properties` nor a changelog version section
- **THEN** its build checks do not fail for that reason

#### Scenario: Tag image publication fails

- **WHEN** a version tag exists but its image publication fails
- **THEN** no GitHub Release is created until that image is published successfully
