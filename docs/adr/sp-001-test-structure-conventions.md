# ADR sp-001: Test structure conventions: @Nested groups, @DisplayName, and Arrange/Act/Assert

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-13

Technical Story: Establish one predictable test shape across the service so tests read as specifications and are consistent for every contributor.

## Context and Problem Statement

As the `review` capability grew, its tests drifted in shape: flat test classes with one method per case, inconsistent naming, and no uniform arrange/act/assert structure. This
makes tests hard to scan, hard to group by the behaviour under test, and produces unhelpful reports (raw method names rather than readable descriptions). How should every test in
this service — unit (`src/test`) and integration (`src/itest`) — be structured so scenarios are easy to locate and reports read as specifications?

## Decision Drivers

* Readability — a reader should find the scenarios for a given method at a glance.
* Reports as specification — test output should describe behaviour, not list method names.
* Consistency — one documented shape new contributors can copy.
* No new tooling — must work with the existing JUnit 5 / AssertJ / Mockito stack.

## Considered Options

* MADR-style convention: `@Nested` per method + `@DisplayName` everywhere + `// Arrange // Act // Assert`.
* `@DisplayName` + AAA only (flat classes, no `@Nested` grouping).
* Leave tests unstructured (status quo — conventions by habit, not enforced).

## Decision Outcome

Chosen option: "`@Nested` per method + `@DisplayName` everywhere + `// Arrange // Act // Assert`", because it is the only option that both groups every scenario under the method it
exercises and makes reports read as a specification, while relying solely on the stack already in use.

All new and modified tests SHALL follow these rules:

1. **Group with `@Nested`.** Each production method (or a coherent group of related behaviours) gets its own `@Nested` inner class holding every scenario for that method — happy
   path, edge cases, failures. Shared `@BeforeEach`/`@Mock` fields, constants, and private helpers stay on the outer class.
   **jqwik exception:** Keep property-only jqwik tests in top-level classes with jqwik `@Label` annotations. The jqwik engine skips classes or properties carrying JUnit Jupiter
   `@DisplayName` annotations and does not discover properties inside JUnit `@Nested` classes. Keep the property body in Arrange/Act/Assert form, and record deliberate-mutant evidence
   in its Javadoc as required by sp-012. Keep JUnit example tests in their own `@DisplayName`/`@Nested` classes.
2. **Describe with `@DisplayName`.** Every test class, every `@Nested` group, and every `@Test` carries a `@DisplayName`. Method display names read
   `"Should <expected behaviour> when <condition>"`; the Java method name stays a concise camelCase summary.
3. **Structure with `// Arrange`, `// Act`, `// Assert`.** Every test body is divided by these comments in that order. An empty step may omit its comment; a combined line uses
   `// Act / Assert`. Assertions live in the Assert block, not interleaved with Act.

These apply equally to `*Test` unit tests and `*Test` integration tests (`extends BaseIntegrationTest`). Integration tests remain flow/feature-oriented (one class per use case,
e.g. `ApproveRequirementTest`); the rules apply within them the same way.

```java
@ExtendWith(MockitoExtension.class)
@DisplayName("ReviewService")
class ReviewServiceTest {

    @Nested
    @DisplayName("approveRequirement")
    class ApproveRequirement {

        @Test
        @DisplayName("Should approve a requirement when the reviewer has permission")
        void approvesRequirement() {
            // Arrange
            final RequirementDecision decision = decision(RequirementDecisionStatus.PENDING);
            when(decisionRepository.findByReviewAndAnchor("review-1", "req-1"))
                .thenReturn(Optional.of(decision));

            // Act
            service.approve("review-1", "req-1");

            // Assert
            assertThat(decision.getStatus()).isEqualTo(RequirementDecisionStatus.APPROVED);
        }

        @Test
        @DisplayName("Should reject approving a requirement that is already rejected")
        void rejectsRejectedRequirement() {
            // Arrange
            final RequirementDecision decision = decision(RequirementDecisionStatus.REJECTED);
            when(decisionRepository.findByReviewAndAnchor("review-1", "req-1"))
                .thenReturn(Optional.of(decision));

            // Act / Assert
            assertThatThrownBy(() -> service.approve("review-1", "req-1"))
                .isInstanceOf(InvalidReviewStateException.class);
        }
    }
}
```

### Positive Consequences

* Test reports read as a specification (class → method group → scenario).
* All scenarios for a method are co-located under one `@Nested` group.
* Uniform AAA structure makes tests fast to scan and review.
* New contributors have one documented shape to copy.

### Negative Consequences

* Slightly more boilerplate per class (`@Nested` wrappers, `@DisplayName`s).
* Existing tests predate this ADR; they were migrated in one pass when it was adopted, and any not yet conforming are migrated as they are next touched.

## Pros and Cons of the Options

### MADR-style: @Nested + @DisplayName + AAA

* Good, because scenarios group under the method they exercise.
* Good, because reports read as behaviour, not method names.
* Good, because it uses only JUnit 5 / AssertJ / Mockito (already present).
* Bad, because it adds per-class boilerplate.

### @DisplayName + AAA only (no @Nested)

* Good, because minimal boilerplate and readable reports.
* Bad, because scenarios for a method are not grouped — a large class stays flat and hard to navigate.

### Leave tests unstructured (status quo)

* Good, because zero migration effort.
* Bad, because shape drifts per author; reports stay unhelpful; no standard to point new contributors at.

## Links

* Governs structure only; coverage targets, mocking policy, and the integration-test harness (`BaseIntegrationTest`) are unchanged.
