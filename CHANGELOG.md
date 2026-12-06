# Changelog

All notable changes to Specmorrow are recorded here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/). The version is `version` in `gradle.properties`.

## Unreleased

## 1.0.0 - 2026-12-06

### Added

- Projects and their members. Administrators create and remove projects and manage membership; owners and administrators rename them.
- Workspace accounts managed through Keycloak.
- GitHub App connections that import OpenSpec snapshots from connected repositories, and discovery of change pull requests every 15 minutes.
- Requirement reviews with decisions, discussion threads and decision imports.
- Approval of fully approved pull requests on GitHub, with a confirmation step and the approval's GitHub status.
- The Angular review workspace.
- One container image that serves the app and the API, with a bundled Keycloak or an existing one.
