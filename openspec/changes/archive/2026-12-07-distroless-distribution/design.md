# Design

## Context

See [proposal.md](proposal.md). Jib layers the Spring jar and bundled frontend over `specmorrow-base`. That base currently uses Ubuntu/Temurin, installs Git with `apt`, and prepares `/var/cache/specmorrow/git` for UID 10001. `GitSourceCache` invokes Git as a native process, including HTTPS transport, and stores its cache on a named volume. The distribution starts Liquibase in the same container. ADRs sp-022, sp-029 and sp-036 govern the image.

## Goals / Non-Goals

**Goals:** Keep the existing Jib publishing and UID 10001 while removing the shell and package manager from the final image. Make Git's HTTPS transport and cache writable in the final image.

**Non-Goals:** Change the Compose topology or application behavior.

## Decisions

1. Keep `specmorrow-base` as Jib's base (sp-036). Use a multi-stage Dockerfile: install an exact Git package version in a Debian 13 builder, then copy Git, its HTTPS helper, templates and required runtime libraries into a Java 25 Debian 13 distroless image pinned by digest. The final stage contains no package manager. Same-release builder and runtime avoid a libc mismatch. Pin the builder image by full version or digest too (sp-022).
2. Keep Jib's `user = '10001'` and prepare the cache directory owned by UID 10001 in the base stage. The first mount of the named `git-cache` volume inherits that ownership. Do not rely on a home directory or interactive credential helper: `GitSourceCache` supplies `HOME`, disables system/global Git configuration and passes the token in the child environment (sp-029).
3. Add a container smoke check to the distribution CI path before publishing. It checks UID 10001, absence of shell and package manager, Java and Git startup, an HTTPS Git fetch, and writable cache. Keep `./gradlew check` for application and frontend behavior. Test the final Jib image, not only the base, so an entrypoint or layer regression is visible.

## Risks / Trade-offs

- Git may call a helper or need a library omitted from the final stage → exercise an actual HTTPS fetch from the final image in CI, with Git's production command and environment.
- Distroless `:nonroot` defaults to UID 65532, whereas the cache expects 10001 → set and verify UID 10001 explicitly.
- A digest and exact Git version require deliberate updates → keep both values in the Dockerfile and review upgrades under sp-022.
- The image has no shell for interactive debugging → use logs or a separate debug image; document this for operators.

## Migration Plan

Publish the next image tag after the smoke check passes. The Compose file and `git-cache` volume remain compatible. Roll back by selecting the previous image tag as described in `docs/production.md`.
