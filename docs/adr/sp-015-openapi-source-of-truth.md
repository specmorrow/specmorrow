# ADR sp-015: OpenAPI is the HTTP contract source of truth

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-13

Technical Story: Keep the HTTP contract consistent across the Spring backend and TypeScript frontend.

## Context and Problem Statement

The frontend and backend use different type systems, so independently handwritten transport models can drift from the HTTP contract. The service needs one reviewable source of
truth that can generate both server and client artifacts.

## Decision Drivers

* Keep server and client contracts synchronized.
* Make API changes reviewable before implementation.
* Avoid duplicate handwritten transport models.

## Considered Options

* OpenAPI contract-first generation for Spring and TypeScript.
* Handwritten DTOs and reflection mappers.
* GraphQL as the primary transport contract.

## Decision Outcome

Chosen option: "OpenAPI contract-first generation", because it provides one reviewable contract for both type systems and prevents silent drift between generated server and client
models.

The repository SHALL commit `openapi/specmorrow.yaml` and generate Spring interfaces/DTOs and a TypeScript client from it. Generated code is not committed.

The root contract references operations under `paths/`, models under `components/schemas/`, and reusable parameters under `components/parameters/` using `$ref`. The build uses the standard OpenAPI Generator Spring templates without a `templates/JavaSpring` override. Gradle generates the Spring types into `build/` before compiling. The frontend generates its `typescript-fetch` client with `@openapitools/openapi-generator-cli` (`frontend/openapitools.json`, the same generator version as Gradle) through `npm run generate-api`, which also applies the post-generation patches in `frontend/scripts/patch-api-client.mjs`; `npm run dev`, `npm test` and `npm run build` run it first.

### Positive Consequences

* Contract changes are visible before implementation.
* Generated transport models remain consistent across clients.
* Pull requests show contract changes, not generator output.

### Negative Consequences

* Every frontend build and test run needs Java and regenerates the client; a generator upgrade changes the client without a reviewable diff.

## Links

* Exception: [sp-041](sp-041-mcp-tool-contract.md) records MCP tool schemas as a contract outside OpenAPI
