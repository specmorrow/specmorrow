# Specmorrow

**Review requirements, not just code.** Specmorrow is a review platform for specifications. It connects to a GitHub repository, imports its [OpenSpec](https://github.com/Fission-AI/OpenSpec) specs and change proposals, and lets a team decide on every requirement before the change is merged.

Each proposed change is shown as a diff against the current baseline. Reviewers approve, request changes, or reject requirement by requirement. Every decision records who made it, when, and which exact text they reviewed. When every requirement in a pull request is approved, Specmorrow approves that pull request on GitHub. Archived changes stay linked to the baseline they produced, so you can always trace who approved what.

> Specmorrow starts with OpenSpec. The model is designed to support more specification formats later.

## How a review works

![Specmorrow review flow: a pull request is discovered, compared with the baseline, decided per requirement, and approved on GitHub](docs/diagrams/review-flow.svg)

1. **Connect a repository.** A project admin picks a configured GitHub App and a repository. Specmorrow imports the default branch as an immutable **baseline snapshot**, pinned to one commit.
2. **Discover changes.** Every 15 minutes (or on demand) Specmorrow finds open pull requests and saves each head revision.
3. **Compare.** Each changed requirement is shown before and after: side by side, unified, or rendered. ADDED, MODIFIED, REMOVED and RENAMED requirements are listed per spec.
4. **Decide.** Reviewers approve, request changes, or reject each requirement. A change request or rejection needs a reason and opens a discussion thread. The author revises the pull request, and the next sync picks up the new revision.
5. **Approve on GitHub.** When every requirement is approved, the GitHub App submits an approving review on the pull request.
6. **Merge and archive.** After merge, the archived change becomes part of the next baseline. Its decisions stay readable, and earlier baselines can be reconstructed from Git history.

## Features

- **Requirement-level decisions** bound to the exact content reviewed, with a full audit trail.
- **Baseline review:** decide on the current specs as well as on proposed changes.
- **Change-request threads** with replies, mentions and resolution status.
- **Archived change history** with comparisons reconstructed from earlier archives.
- **Analytics** for review progress and per-reviewer outcomes.
- **Decision import** to bring in existing review records, attributed to project members.
- **Multiple GitHub Apps** per deployment. Keys stay in your secret store, never in the database or the browser.

## Architecture

![Specmorrow architecture: one container serves the Angular app and the API behind an optional TLS proxy, with Keycloak, PostgreSQL, a local Git cache, and GitHub](docs/diagrams/architecture.svg)

Specmorrow is a **modular monolith** (Spring Boot with Spring Modulith). One container image serves both the Angular single-page app and the REST API on port 8080.

| Module | Responsibility |
| --- | --- |
| `project` | Projects, membership and member-scoped access |
| `openspec` | GitHub connections, baseline snapshots, pull request discovery, the Git source cache |
| `review` | Comparisons, decisions, change-request threads, analytics, decision import, PR approval |
| `account` | Managed user accounts through the Keycloak admin API |
| `common`, `infra` | Shared persistence, caching, scheduling, security, Feign and resilience configuration |

| Layer | Technology |
| --- | --- |
| Backend | Java 25, Spring Boot, Spring Modulith, Spring Security (OAuth2 resource server), OpenFeign, Resilience4j |
| API | OpenAPI-first: the contract in `openapi/` generates server and client code |
| Persistence | PostgreSQL 17, Liquibase, Hibernate Envers for entity history, ShedLock for scheduled jobs |
| Identity | Keycloak (OIDC with PKCE). The backend validates JWTs and resolves actor names from Keycloak |
| Source access | GitHub App installation tokens. Files and history come from a private bare Git cache |
| Frontend | Angular 22, `oidc-client-ts`, Vitest |
| Runtime | One container image built with Jib; PostgreSQL and Keycloak alongside; TLS from your own reverse proxy |

GitHub access is read-only, with two exceptions: submitting a pull request review, and, when a member asks through the [MCP endpoint](docs/mcp.md), opening a change proposal as a pull request. Specmorrow never merges, dismisses reviews, or changes repository settings.

## Quick start

**Prerequisites:** JDK 25, Docker with Compose, Node `22.23.5` (see `frontend/.nvmrc`), and Git 2.31 or later.

```sh
# 1. Start PostgreSQL and Keycloak (with the specmorrow realm)
docker compose -f infra/dev/compose.yaml up -d

# 2. Start the backend on http://localhost:5002 (profile "dev"), without building the frontend into it
./gradlew bootRun -PskipFrontend

# 3. Start the frontend on http://localhost:5173
cd frontend
npm ci
npm run dev
```

`npm run dev`, `npm test` and `npm run build` first regenerate the API client into `frontend/src/app/core/api/generated` from the OpenAPI contract (`npm run generate-api`, which needs Java). Generated code is not committed.

Open <http://localhost:5173> and sign in with the local development account `admin` / `admin-dev-only`. It exists only in the imported development realm.

If port 5432 or 8081 is taken, set `POSTGRES_PORT` or `KEYCLOAK_PORT` for both `docker compose` and `./gradlew`.

To import real repositories, register a GitHub App and set `GITHUB_APP_ID` and `GITHUB_APP_PRIVATE_KEY`. See [GitHub OpenSpec connections](docs/github-openspec.md) for permissions and configuration.

## Running in production

Specmorrow ships as one container image that serves the app and the API, published on the GitHub Container Registry as `ghcr.io/specmorrow/specmorrow`. The production server only pulls that image. It needs Docker with Compose 2.20 or later, not a JDK or Node. The Compose file runs the image together with PostgreSQL and, unless you use a Keycloak you already run, its own Keycloak:

```sh
git clone https://github.com/<owner>/specmorrow.git && cd specmorrow
cp infra/dist/.env.example infra/dist/.env   # fill in the values; set SPECMORROW_VERSION to a release tag
docker compose -f infra/dist/compose.yaml up -d
```

The database schema is migrated when the app starts. Put your own reverse proxy (for example Caddy, Traefik or a cloud load balancer) in front for TLS, with one public host name for the app and one for Keycloak. See [Running Specmorrow in production](docs/production.md) for the host names, the environment variables, using an existing Keycloak, the first admin user and backups.

### Upgrading

Set `SPECMORROW_VERSION` in `.env` to the new release, then:

```sh
docker compose -f infra/dist/compose.yaml pull
docker compose -f infra/dist/compose.yaml up -d
```

Schema changes are additive, so you can roll back by setting the previous version and running the same two commands. Pin a release tag rather than `latest`, so an upgrade only happens when you choose it.

### Building the image

The image is built with [Jib](https://github.com/GoogleContainerTools/jib), with no Dockerfile for the app itself. The Gradle build compiles the Angular app into the jar, so the one image contains both. Jib cannot install packages, and the backend needs the `git` command for its source cache. A small base image in `infra/backend-base` adds it:

```sh
docker build -t specmorrow-base infra/backend-base

# build into the local Docker daemon as ghcr.io/specmorrow/specmorrow:latest and :<commit sha>
./gradlew jibDockerBuild

# or build and push to ghcr.io (after docker login ghcr.io)
./gradlew jib
```

To run your own build, set `SPECMORROW_VERSION=latest` in `.env`.

Every merge to `main` gets a `chore(release): <version>` commit from the release app. The version bump comes from the pull request's Conventional Commits title and the entries from `## Unreleased` in `CHANGELOG.md`. The build for that commit publishes `ghcr.io/specmorrow/specmorrow:<commit sha>` and `:main`, tags the commit with the version in `gradle.properties`, publishes the `:<version>` image and creates a GitHub Release after the image succeeds. Pull requests do not change the version. The release app needs the secrets `RELEASE_APP_ID` and `RELEASE_APP_PRIVATE_KEY` and a bypass on the `main` ruleset. Maintainers can still run `./gradlew release` locally when needed. After the first publish, set the package visibility to public.

## Testing

```sh
./gradlew check              # unit, ArchUnit, integration and frontend tests, Checkstyle, ESLint and itest coverage checks; -PskipFrontend leaves the frontend out
./gradlew integrationTest    # integration tests only; starts infra/dev/compose.yaml itself
cd frontend && npm test && npm run lint && npm run build
cd frontend && npm run e2e   # Playwright smoke tests; run `npm run e2e:install` once first
openspec validate --all      # specs and change proposals
```

The frontend is layered into `core/`, `shared/`, `features/` and `shell/` (see `frontend/src/app/README.md`); ESLint enforces the import direction. `npm run storybook` shows the design-system components on <http://localhost:4400>.

Every OpenAPI operation has a matching integration test class. `./gradlew check` fails when one is missing. The Build workflow runs the same checks on every pull request.

## Spec-driven development

Specmorrow is built the way it asks teams to work:

- **Behaviour** is specified in [`openspec/specs`](openspec/specs). Every requirement has a stable ID, such as `SP-RV-0005`.
- **Changes** start as an OpenSpec proposal in `openspec/changes/` and are archived after implementation.
- **Architecture decisions** are recorded as ADRs in [`docs/adr`](docs/adr) with the `sp-` prefix, and are normative for all code.

Read [`AGENTS.md`](AGENTS.md) before contributing. It describes the workflow, the checks to run, and the ADR compliance summary expected with every change.

## Contributing

Issues and pull requests are welcome. For a behaviour change, open an OpenSpec change proposal first so the requirements can be reviewed before the code.

## Diagrams

The diagrams are made with [Archify](https://github.com/tt-a1i/archify). Their sources are in [`docs/diagrams/source`](docs/diagrams/source). To change one, edit the JSON, then render and export it:

```sh
node <archify>/bin/archify.mjs finalize workflow docs/diagrams/source/review-flow.archify.json .archify/review-flow.html --quality showcase
rm docs/diagrams/review-flow.svg   # export-svg refuses to overwrite
node <archify>/bin/export-svg.mjs .archify/review-flow.html docs/diagrams/review-flow.svg auto
```

The exported SVGs follow the reader's light or dark theme.

## License

[MIT](LICENSE)
