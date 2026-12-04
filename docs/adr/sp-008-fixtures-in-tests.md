# ADR sp-008: Fixtures in tests: builder-returning unit fixtures, built-DTO itest fixtures, in-test WireMock stubs

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-13

Technical Story: Codify the test data setup pattern already in use across `review`, `review`, `project`, and `comment`, so new modules (e.g. `review`, `validation`) follow the same
shape instead of reinventing it.

## Context and Problem Statement

Every module's tests need to construct entities, request DTOs, and (for itests) stubbed HTTP responses. Left to each author, this drifts: some tests inline every field, some
duplicate the same "active project with an imported change" setup across a dozen methods, some load static JSON files nobody remembers to update. This service already converged on
a pattern without ever writing it down — a shared `*Fixture` class per module in `src/test`, a `*ITestFixture` class per module in `src/itest`, and WireMock stubs declared inline
with
`stubFor(...)` rather than static `mappings`/`__files` JSON (which exist as empty scaffold directories and are unused). How should test data — entities, request DTOs, and stubbed
external responses — be constructed, so setup is reusable, unique-constraint-safe, and consistent for every contributor?

## Decision Drivers

* Reuse without duplication — a canonical active project or imported-change request should be defined once per module, not copy-pasted per test class.
* Override, don't reconstruct — a test that needs a small variation (a different status, a different project name) should override one field, not rebuild the whole object.
* Itest data must survive real constraints — `BaseIntegrationTest` commits data through real HTTP calls (no transactional rollback for cross-method state), so itest fixtures must
  avoid unique-constraint collisions (e.g. one project/repository association per project) across methods and classes in the same JVM run.
* No new tooling — must work with the existing JUnit 5 / Lombok `@Builder` / MockMvc / `spring-cloud-contract-wiremock` stack.

## Considered Options

* **Convention already in use**: builder-returning `*Fixture` per module for unit tests, built-DTO `*ITestFixture` per module for itests (with atomic-counter uniqueness helpers),
  WireMock stubs declared inline via `stubFor(...)`.
* Static JSON fixture files (`wiremock/mappings` + `wiremock/__files`, `@Sql` seed scripts) loaded by convention/annotation.
* No shared fixtures — every test constructs its own objects inline, always.

## Decision Outcome

Chosen option: "Convention already in use", because it is what every existing module (`review`, `review`, `project`, `comment`) already does consistently, it requires no new
tooling, and it satisfies all three decision drivers (reuse, override, uniqueness) without introducing static fixture files that drift from the schema they describe.

All new and modified tests SHALL follow these rules:

1. **Unit tests (`src/test`): build inline for a single simple case; reach for a `*Fixture` class once an object is reused across tests or has enough required fields that inlining
   would obscure the scenario.** A `*Fixture` class (e.g. `ProjectFixture`) is `final` with a private constructor, and its factory methods **return the Lombok builder, not a built
   instance** (`Project.ProjectBuilder<?, ?> project()`), so each call site overrides only the fields it cares about: `ProjectFixture.project().status(ACTIVE).build()`. Trivial,
   single-use objects (e.g. `RequirementDecision.builder().status(from).build()` in a parameterized test) stay inline — they don't need a fixture.
2. **Integration tests (`src/itest`): construct request DTOs via a `*ITestFixture` class per module** (e.g. `ProjectITestFixture`, `ReviewITestFixture`), mirrored across modules.
   Unlike unit fixtures, these return **built** DTOs (`CreateProjectRequest`, not a builder) — the itest arranges state by POSTing the canonical request through the real endpoint,
   so there's no field left for the call site to override; variants get their own named method (`projectRequest(number)`) instead of builder chaining.
3. **Give itest fixtures a uniqueness escape hatch when data is DB-committed and constrained.** Itests run `SAME_THREAD` but committed rows outlive their test method (no
   transactional rollback across `BaseIntegrationTest` calls), so a fixture whose target has a uniqueness constraint (one active review per project, a unique connected repository)
   must expose both a fixed canonical value (for tests that don't care about collisions) and a monotonic-counter variant (`uniqueProjectRequest()`, backed by a private
   `AtomicLong`) for tests that create many instances or assert exact counts.
4. **Stub external HTTP responses inline with `stubFor(...)`; do not add static WireMock mapping/response files.** `BaseIntegrationTest` wires `@AutoConfigureWireMock` pointed at
   `classpath:/wiremock`, but every current stub is declared inline in the test method via `WireMock.stubFor(...)` (see `GitHubSyncTest`, `ITestUtil.jsonResponse`) so the request
   matcher and response payload sit next to the scenario that needs them. The `wiremock/mappings` and `wiremock/__files` directories remain empty scaffolding; do not populate
   them — a static mapping file separates the stubbed response from the test asserting on it and goes stale silently when the upstream contract changes.

```java
// Unit fixture: returns a builder, not a built instance.
public final class ProjectFixture {
    public static Project.ProjectBuilder<?, ?> project() {
        return Project.builder()
            .name("SpecMorrow").scope(ProjectScope.TEAM).status(ProjectStatus.ACTIVE);
    }
}

// Usage: override only what the scenario needs.
final Project project = ProjectFixture.project().status(ProjectStatus.ARCHIVED).build();
```

```java
// Itest fixture: returns a built request DTO; uniqueness via a monotonic counter.
public final class ProjectITestFixture {
    private static final AtomicLong UNIQUE_PROJECT_SEQ = new AtomicLong();

    public static CreateProjectRequest projectRequest() {
        return projectRequest("Jane Doe");
    }

    public static CreateProjectRequest uniqueProjectRequest() {
        return projectRequest("SpecMorrow-" + UNIQUE_PROJECT_SEQ.incrementAndGet());
    }
}
```

```java
// WireMock stub: declared inline, next to the scenario using it.
stubFor(get(urlPathEqualTo("/github/repos/specmorrow/specmorrow/pulls"))
    .

willReturn(okJson("[{\"number\":42,\"title\":\"Add review workflow\"}]")));
```

### Positive Consequences

* One canonical object per shape, per module — no re-derived active-project setup copy-pasted across test classes.
* Builder-returning unit fixtures let every scenario override exactly the field under test, keeping `@Nested` scenarios (per [sp-001](sp-001-test-structure-conventions.md)) terse.
* Itest fixtures avoid the real failure mode of this harness — 409s from unique-constraint collisions across methods sharing a JVM — via a documented counter escape hatch.
* WireMock stubs stay next to the assertions that depend on them; nothing goes stale in a separate mapping file nobody remembers to update.
* No new tooling: Lombok `@Builder`, JUnit 5, and `spring-cloud-contract-wiremock` are already in the stack.

### Negative Consequences

* Two different fixture shapes (builder-returning vs. built-instance) across `src/test` and `src/itest` is one more thing for a new contributor to learn, even though each shape
  fits its harness's constraints.
* `review` and `validation` currently have no `*Fixture`/`*ITestFixture` of their own (objects are still built inline); they graduate to a dedicated fixture class the first time a
  shape is reused across two or more test methods/classes, per rule 1 — this is expected drift, not a violation, until that threshold is hit.

## Pros and Cons of the Options

### Convention already in use (builder-returning unit fixture / built-DTO itest fixture / inline WireMock stubs)

* Good, because it matches what four modules already do — zero migration cost, only documentation.
* Good, because builder-returning fixtures compose with per-scenario overrides without extra methods per variant.
* Good, because itest fixtures' uniqueness counters prevent collisions when several tests create projects or import the same change shape.
* Bad, because it is two shapes, not one, depending on which test tree you're in.

### Static JSON fixture files (WireMock mappings/`__files`, `@Sql` seeds)

* Good, because it decouples large payloads from test code.
* Bad, because a JSON file drifts from the contract or schema it represents with no compiler or reviewer catching it, and this repo has never needed one — `mappings`/`__files`
  exist as empty scaffolding today.
* Bad, because `@Sql` seed scripts duplicate what `BaseIntegrationTest`'s real HTTP-driven arrange step already does, and would need to be kept in sync with Liquibase changes by
  hand.

### No shared fixtures — always construct inline

* Good, because there's no fixture class to learn or navigate to.
* Bad, because it is the status quo this ADR replaces in spirit: canonical objects get re-derived per test class, and unique-constraint collisions in itests get rediscovered and
  re-fixed ad hoc instead of once in a shared counter helper.

## Links

* Complements [sp-001](sp-001-test-structure-conventions.md) (test structure) and [sp-003](sp-003-itest-named-request-helpers.md) (itest request helpers): fixtures supply the data
  those Arrange steps and named request helpers consume. Coverage targets, mocking policy, and the `BaseIntegrationTest` harness itself are unchanged.
