# Tasks

## 1. Runtime image

- [x] 1.1 Replace the final stage of `infra/backend-base/Dockerfile` with a digest-pinned Java 25 Debian 13 distroless image, copy an exact-version native Git runtime from a pinned Debian 13 builder, and verify `docker build -t specmorrow-base infra/backend-base` succeeds.
- [x] 1.2 Preserve UID 10001 and ownership of `/var/cache/specmorrow/git`; verify a UID 10001 container can initialize a repository there and fetch a public GitHub repository over HTTPS.

## 2. Distribution checks and guidance

- [x] 2.1 Add a smoke check for the final Jib image to the distribution CI job, covering Java and Git startup, HTTPS Git access, UID 10001, writable cache, and absent shell/package manager; verify the CI command succeeds locally or in a CI run before publishing.
- [x] 2.2 Update `docs/production.md` to explain the shell-free runtime and image build; verify its build commands and image description match the Dockerfile and workflow.

## 3. Integration verification

- [x] 3.1 Run `openspec validate distroless-distribution` and `./gradlew check`; verify both pass, including the existing `GitSourceCacheTest` and web app tests.

## Workflow follow-up

- After implementation is agreed, verified, and reviewed, archive this change and verify the resulting main spec.
