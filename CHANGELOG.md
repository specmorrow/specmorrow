# Changelog

All notable changes to Specmorrow are recorded here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/). The version is `version` in `gradle.properties`.

Write your entries under `## Unreleased`, in the pull request, grouped as `### Added`, `### Changed` or `### Fixed`. After each merge, the release app moves them under the
next version in a `chore(release):` commit on `main` and leaves `## Unreleased` empty. A pull request without entries gets one line from its title.

## Unreleased

## 1.10.1 - 2026-12-10

### Fixed

- Users are no longer signed out repeatedly. The web app now uses the renewed access token for later requests, renews an expired one on page load, and signs out only when the renewal fails. The bundled realm issues 5-minute access tokens and keeps sessions for 30 days idle and 90 days at most; the web client caps its own sessions at 8 hours idle and 24 hours. A realm imported earlier needs these values set by hand (see the production guide).

## 1.10.0 - 2026-12-09

### Added

- A change with no assigned requester now reads as requested by the requester of the oldest change request linked to it through a proposal. An assigned requester still wins, and clearing it falls back to the linked one. The overview names the change request, and My reviews counts the derived requester.

## 1.9.0 - 2026-12-09

### Added

- Log every exception a controller throws: client errors at `warn` with method, path, status and problem detail, anything else at `error` with its stack trace.

### Changed

- `propose_change` takes optional `clarifications`; they are posted as a reply on the change request it answers, before the pull request opens.
- A change-request quote selected on the page is matched against the requirement's rendered words, so a selection across a heading, list item or link is no longer rejected.
- Pull requests opened by the change proposal tool get the Conventional Commits title `docs(openspec): propose change <name>`, and the same commit message.
- The review page shows the server's reason when a decision cannot be saved, and logs the failure to the browser console.

## 1.8.6 - 2026-12-09

### Changed

- Cache the openapi-generator jar to avoid Maven Central 429s. <!-- from the pull request title -->

## 1.8.5 - 2026-12-09

### Fixed

- Add error handling and failure logging to KeycloakAdminClient. <!-- from the pull request title -->

## 1.8.4 - 2026-12-08

### Fixed

- Resolve SonarCloud findings: static search SQL, documented CSRF opt-out for the stateless API, linear-time regexes in the Java and frontend markdown parsers (shared line scanners in `markdown-lines.ts`), non-final `equals`/`hashCode` on the JPA base entity, and page loads started from `ngOnInit`.

## 1.8.3 - 2026-12-08

### Fixed

- Resolve SonarCloud findings: a possible null access in requirement search, regex alternation precedence in the spec parser, array-aware `equals`/`hashCode`/`toString` on Git records, and `ReviewMention.requester` renamed to `forRequester`. Sonar no longer reports JUnit `@Nested` test classes as empty.

## 1.8.2 - 2026-12-08

### Changed

- Mint the internalRef at persist and add ADRs sp-043 to sp-046. The date inside an `internalRef` is now the moment the id is drawn, not `createdAt`.

## 1.8.1 - 2026-12-08

### Changed

- The release version and changelog section are committed to `main` by a GitHub App after each merge, not by a bot commit on every pull request.

## 1.8.0 - 2026-12-07

### Changed

- The published image runs on a distroless Java 25 runtime without a shell or package manager. Native Git, HTTPS trust and the writable Git cache for UID 10001 are kept, and CI smoke-tests the final image before it publishes.

## 1.7.3 - 2026-12-07

### Fixed

- The main workflow is valid again: the publish call allows the `contents: write` its release job requests.

## 1.7.2 - 2026-12-07

### Added

- Successful main builds now cut a version tag, publish the tagged image, and create a GitHub Release.
- Change requests link to the proposals that created them (`link-change-requests-to-proposals`, work in progress).


## 1.7.1 - 2026-12-06

### Fixed

- Proposal calls to GitHub got the default 1 second time limit and failed with a 504 against a real repository. They now have their own time limiters, and a branch left behind by a failed `createRef` is removed.




## 1.7.0 - 2026-12-06

### Added

- The `propose_change` MCP tool and prompt. They open a change pull request under `openspec/changes/<name>/` with the project's GitHub App and block on conflicting drafts.




## 1.6.0 - 2026-12-06

### Added

- Spec knowledge MCP tools, protected-resource metadata and client documentation.




## 1.5.0 - 2026-12-06

### Added

- Knowledge query, open changes and conflict check services.




## 1.4.0 - 2026-12-06

### Added

- An index of every saved baseline by requirement, with its references, and a backfill for existing baselines.




## 1.3.0 - 2026-12-06

### Added

- Parsing of main specs, references and deltas for the spec knowledge index.




## 1.2.0 - 2026-12-06

### Changed

- Tokens must carry the Specmorrow audience.

### Added

- The `specmorrow-mcp` Keycloak client.




## 1.1.0 - 2026-12-06

### Added

- The MCP server dependency and the `/mcp` endpoint, with ADR sp-041 and the `SP-K` requirement prefix.




## 1.0.2 - 2026-12-06

### Fixed

- The browser tab title is now Specmorrow.

### Changed

- The design system moved to Storybook; the `/design-system` page and its landing-page link are gone.




## 1.0.1 - 2026-12-06

### Changed

- Every push to main publishes the image as `:sha` and `:main`. Releases are cut locally with `./gradlew release`, and the tag push adds the `:tag` image.




## 1.0.0 - 2026-12-06

### Changed

- The image is published to ghcr.io instead of Docker Hub.




## 0.15.2 - 2026-12-03

### Fixed

- The local Keycloak admin has a complete profile, so sign-in works.




## 0.15.1 - 2026-12-03

### Fixed

- A failing pull request no longer blocks the others during discovery, closed pull requests are settled, and the sync honours the configured limits.




## 0.15.0 - 2026-12-03

### Added

- One container image that serves the app and the API, with a bundled Keycloak or an existing one.




## 0.14.0 - 2026-11-17

### Added

- Administrators can remove a project and its data.




## 0.13.0 - 2026-11-14

### Added

- A confirmation step before a pull request is approved, and the approval's GitHub status.




## 0.12.0 - 2026-11-09

### Added

- Approval of a fully approved pull request on GitHub.




## 0.11.0 - 2026-11-09

### Added

- Tokens from several Keycloak issuers are trusted.




## 0.10.0 - 2026-10-25

### Added

- The Angular review workspace.




## 0.9.0 - 2026-10-25

### Added

- Requirement reviews with decisions, discussion threads and decision imports.




## 0.8.0 - 2026-10-16

### Added

- Discovery of change pull requests every 15 minutes.




## 0.7.0 - 2026-10-16

### Added

- GitHub App connections that import OpenSpec snapshots from connected repositories.




## 0.6.0 - 2026-10-16

### Added

- Workspace accounts managed through Keycloak.




## 0.5.0 - 2026-10-16

### Added

- Projects and their members. Administrators create projects and manage membership; owners and administrators rename them.




## 0.4.0 - 2026-10-13

### Added

- Server and client code generated from an OpenAPI-first contract.




## 0.3.0 - 2026-10-13

### Added

- The API as a Keycloak resource server.




## 0.2.0 - 2026-10-13

### Added

- PostgreSQL persistence with auditing and idempotency keys.




## 0.1.0 - 2026-10-13

### Added

- Health and info endpoints with JSON logging.
