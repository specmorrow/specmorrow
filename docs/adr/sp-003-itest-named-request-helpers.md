# ADR sp-003: Integration tests: wrap every HTTP call in a named request helper

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-13

Technical Story: Make integration tests read as sequences of API operations rather than raw HTTP plumbing, so the endpoint under test is named once and every scenario reads the
same way.

## Context and Problem Statement

Integration tests (`src/itest`, `extends BaseIntegrationTest`) drive the real HTTP surface through one low-level primitive, `execute(url, method, parameters, content[, headers])`.
Left unwrapped, that primitive appears inline in test bodies as `execute("/projects/" + ref, HttpMethod.GET, null, null)`: the URL is built by string concatenation at the call
site, the HTTP verb and the two trailing `null`s are noise, and the same call is copy-pasted across scenarios and classes. The endpoint being exercised is buried in an argument
list rather than named. Some tests already wrap calls in helpers (`getProject`, `close`, `revoke`, `projectUrl`); others call `execute(...)` inline — so the same GET-a-project
operation reads two different ways in two neighbouring files. How should integration tests invoke the HTTP surface so each project/review operation is named once, scenarios read as
a list of operations, and the shape is consistent for every contributor?

## Decision Drivers

* Readability — a test body should read as the API operations it performs, not as HTTP request construction.
* Single source of truth per operation — a route or its verb is written once, not re-concatenated at every call site.
* Consistency — one documented shape every itest follows, extending the structure conventions in [sp-001](sp-001-test-structure-conventions.md).
* Keep the shared base test small — domain endpoint helpers should not accumulate on `BaseIntegrationTest`.

## Considered Options

* Named request helper per operation: every `execute(...)` call sits behind a private helper named for the API operation.
* Inline `execute(...)` everywhere (status quo — call the primitive directly, concatenate URLs at the call site).
* A fluent request builder / DSL layered over MockMvc.

## Decision Outcome

Chosen option: "Named request helper per operation", because it names each operation once and makes every scenario read as a list of operations. Shared endpoint helpers are grouped
into test-only API clients by capability, while the existing `BaseIntegrationTest` remains the common MockMvc and authentication harness.

All integration tests SHALL follow this rule:

1. **No inline `execute(...)` in a test body.** Every call to the `BaseIntegrationTest.execute(...)` primitive lives inside a private helper method; a `@Test` body calls the
   helper, never `execute(...)` directly.
2. **Name the helper for the API operation**, not for the HTTP verb — `getProject`, `createProject`, `suspend`, `revoke`, `addAuthorizedEntity` — so the call site reads as the
   business operation. The helper owns the route, the verb, and the trailing `null`s; it takes the varying inputs (a ref, a request body) as parameters and returns
   `ResultActions` so the scenario keeps control of the assertions.
3. **Keep helper scope appropriate.** An operation used by one class stays a private helper on that class (alongside the `@Nested` groups, per
   [sp-001](sp-001-test-structure-conventions.md)); an operation reused across classes belongs on a test-only `<Capability>ApiTestClient` (for example `ProjectApiTestClient` or
   `AccountApiTestClient`). These clients own endpoint routes, request bodies, authentication setup, and optional request headers. `BaseIntegrationTest` owns only shared test setup,
   low-level infrastructure helpers, and accessors that construct those clients. Keep these clients under `src/itest`; they are not production services.
4. **Cover every HTTP API operation through the HTTP layer.** Each operation declared by an API controller SHALL have at least one integration test under `src/itest` that invokes
   its HTTP endpoint through `MockMvc` and verifies its observable response or access behavior. Name the test class and nested group for that operation, following the pattern used by
   the project package. A test that calls an application service directly does not satisfy this requirement; service-level tests are supplementary.
5. **Trace tests to OpenSpec scenarios and validate the change.** Tests for a change SHALL cover every scenario in each affected OpenSpec requirement at the appropriate test layer.
   Scenarios that define HTTP or API behavior SHALL have integration-test coverage. Before archiving the change, run the relevant test suites and `openspec validate <change>`; resolve
   uncovered scenarios and validation errors.

```java

@Transactional
@DisplayName("GetProject")
class GetProjectTest extends BaseIntegrationTest {

    @Nested
    @DisplayName("Get")
    class Get {

        @Test
        @DisplayName("Should return the project with its imported changes")
        void returnsProjectWithChanges() {
            // Arrange
            final ProjectDto created = createProject(projectRequest("SpecMorrow"));

            // Act
            final ResultActions response = getProject(created.getInternalRef());

            // Assert
            response.andExpect(status().isOk());
        }
    }

    // Names the operation once; the route, verb, and trailing nulls live here, not in the test body.
    private ResultActions getProject(final String internalRef) {
        return execute("/projects/" + internalRef, HttpMethod.GET, null, null);
    }
}
```

### Positive Consequences

* Test bodies read as a list of API operations; the endpoint under test is named, not spelled out as a URL + verb + nulls.
* A route or verb is written once per operation, so an endpoint change touches one helper, not every call site.
* The same operation reads identically across every itest — no more `getProject(...)` in one file and inline `execute("/projects/" + ...)` in the next.
* Extends sp-001 while keeping the common test harness small and endpoint helpers grouped by capability.

### Negative Consequences

* A small test-only API client is maintained for each capability with shared operations.
* Existing tests predate this ADR; inline calls are wrapped in one pass when it is adopted, and any not yet conforming are migrated as they are next touched.

## Pros and Cons of the Options

### Named request helper per operation

* Good, because each operation is named once and scenarios read as operations, not HTTP plumbing.
* Good, because a route/verb change is a one-line edit in the helper.
* Good, because it reuses MockMvc and the existing authentication setup without adding production code or dependencies.
* Bad, because it adds one helper method per operation a class uses.

### Inline `execute(...)` everywhere (status quo)

* Good, because zero indirection — the call is right there in the test.
* Bad, because the endpoint is buried in an argument list, URLs are re-concatenated at every call site, and the same operation drifts in shape between files.

### Fluent request builder / DSL over MockMvc

* Good, because a rich DSL can read very fluently (`get("/projects").expectStatus(OK)`).
* Bad, because it is new machinery to build, learn, and maintain for a harness that already has a working primitive — disproportionate to the problem (YAGNI).

## Links

* Extends [sp-001](sp-001-test-structure-conventions.md) (test structure conventions); governs how itests invoke the HTTP surface only. The `BaseIntegrationTest` remains the shared
  harness, and this ADR defines where named endpoint helpers live.
