# ADR sp-043: A mutation service resolves a record a request names before mapping, and the mapper receives it as a second source parameter

* Status: proposed
* Deciders: @mdasberg
* Date: 2026-12-08

Technical Story: A request that names another record by its public reference can be mapped first, and the reference then set on the mapped entity with `toBuilder()`, with the lookup nested in the call. The reference is then set outside the mapper that builds everything else. Each mutation that stores such a reference needs the same shape.

## Context and Problem Statement

A request often names another record by its public reference (sp-011): a record's project, an entity's owner. The service must check that the record exists, refuse the request naming the field when it does not, and store the entity pointing at the record. A mapper cannot look the record up. A MapStruct method can take the record as a second source parameter, but when the record has properties of the same names as the request (a record that references one of its own kind), MapStruct reports "Several possible source properties" for each. Where does the lookup go, and how does the entity get its reference?

## Decision Drivers

* The mapper builds the whole entity, so a reader finds every field of it in one place.
* One lookup per request, and one place that refuses an unknown reference.
* Consistency: one documented shape new mutation methods can copy.
* No new tooling, and no repository inside a mapper: a mapper stays the generated one, built with `Mappers.getMapper` in a unit test and never mocked (sp-018).

## Considered Options

* Map the request, then set the reference on the result with `toBuilder()`.
* A mapper that looks the record up itself, as an abstract class with an injected repository.
* The service resolves the record first, and passes it to the mapper as a second source parameter.

## Decision Outcome

Chosen option: "the service resolves the record first, and passes it to the mapper as a second source parameter", because the mapping stays complete and declarative, the lookup and the refusal stay in the service where the other checks are, and the mapper stays a plain interface that a unit test builds with `Mappers.getMapper`.

The rules every mutation service that stores a reference to another record SHALL follow:

1. **Resolve before mapping.** The service looks the record up once through its repository's finder by public reference. It returns the stored record, or `null` when the request names none and the reference is optional. It throws the module's own exception naming the request field when the reference is malformed or no record holds it (sp-006), with the same detail for both and without echoing the reference; a malformed reference is not looked up. A module that accumulates failures (sp-006) adds this one to its list instead of throwing at once.
2. **Three named steps.** The method resolves, maps and saves as separate statements, each into its own `final` local (sp-040), so a reader sees the order: resolve the record, map the entity with it, save the entity (the example below).
3. **The mapper takes the record as a second source parameter.** The create method takes the request and the resolved record, and maps the entity's property from the record with `@Mapping(target = "<property>", source = "<record>")`. The request's reference field is not mapped. When the record has properties of the same names as the request, every shared property names its source, `@Mapping(target = "x", source = "request.x")`, or MapStruct refuses to compile.
4. **The reference is immutable where the rule says so.** A reference that is fixed at creation is a column that is not updatable.

```java
// service: <Record> is the record the request names, <Entity> the entity the request creates
final <Record> record = <record>Repository.findByInternalRef(request.get<Field>())
        .orElseThrow(() -> new <Module>RequestException("<field>"));
final <Entity> entity = mapper.to<Entity>(request, record);
final <Entity> saved = repository.save(entity);

// mapper
@Mapping(target = "<property>", source = "<record>")
<Entity> to<Entity>(<Request> request, <Record> <record>);
```

For example, a request that creates an entity inside a project names it with `projectRef`: the record is the `Project`, the property is `project`, and `projectRef` itself is not mapped.

A reference that is checked but not stored on the entity (a lookup only for a rule) is not covered: the service checks it and the mapper does not take it. How a read maps a stored reference back to its public form is unchanged.

### Positive Consequences

* Every field of the entity, the reference included, is mapped in the mapper.
* The lookup, the refusal and the one query sit in the service, next to the other checks.
* Unit tests of the service use the generated mapper and stub only the repository.

### Negative Consequences

* When the record and the entity are of one kind, every shared property needs its own `@Mapping(..., source = "request.x")`, and a new request field needs one too. MapStruct fails the build when one is missing (`unmappedTargetPolicy = ERROR`, sp-018), so the cost is boilerplate, not a silent gap.
* A request naming two records needs two record parameters, and two sets of source names where the kinds clash.
* Enforced by review only. Existing code is aligned as it is next touched, not in a sweep.

## Pros and Cons of the Options

### Map the request, then set the reference with `toBuilder()`

* Good, because it needs no mapper feature.
* Bad, because the entity is built in two places, and the mapped entity briefly lacks the reference.
* Bad, because it asks the next author to remember the second step, and an `ignore = true` with a reason (sp-007) is needed.

### A mapper that looks the record up itself

* Good, because the service is one line shorter.
* Bad, because the mapper becomes an abstract class with a repository, so a unit test cannot use `Mappers.getMapper` and must build a Spring context or a mock.
* Bad, because a refusal thrown from inside a mapping hides where the request is checked.

### The service resolves first, and passes the record as a second source parameter

* Good, because of the drivers above.
* Bad, because of the boilerplate above.

## Mechanical test

None yet. Review checks that a create mapping which stores a reference to another record takes it as a second source parameter, has no `toBuilder()` after the mapping to set it, and has no repository in a mapper.

## Links

* [sp-004: Service decomposition: one mutation service and one query service per aggregate](sp-004-mutation-and-query-services.md)
* [sp-006: Request validation: generated bean-validation vs in-service accumulation, chosen per module](sp-006-request-validation-bean-vs-in-service.md)
* [sp-007: MapStruct: every `@Mapping(ignore = true)` must state why](sp-007-mapstruct-ignore-requires-comment.md)
* [sp-011: The surrogate primary key never crosses the API boundary, enforced by an ArchUnit rule](sp-011-surrogate-id-never-crosses-the-api-boundary.md)
* [sp-014: Use a Spring Modulith modular monolith](sp-014-modular-monolith.md)
* [sp-018: Spring application conventions for N-tier modules](sp-018-spring-application-conventions.md)
* [sp-040: Java locals and parameters are final unless they are reassigned](sp-040-final-locals-and-parameters.md)

Governs a mutation that stores a reference to another record by its public reference. The module boundary (sp-014) is unchanged: the record resolved belongs to the same module, or is read through that module's published API.
