# ADR sp-018: Spring application conventions for N-tier modules

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-14

Technical Story: Adopt common Spring conventions while preserving Specmorrow's N-tier module structure and existing modular monolith decisions.

## Context and Problem Statement

Common Spring conventions include proposed `web` and `domain` package names conflict with the N-tier `api`, `entity`, `repository`, and `service` structure requested for Specmorrow and used by its project module. Specmorrow also has local decisions for one operation service per action, a modular monolith, OpenAPI-generated DTOs, and MapStruct.

## Decision Drivers

* Keep module structure consistent with Specmorrow ADRs sp-004 and sp-014.
* Adopt reusable Spring conventions without importing an incompatible package layout.
* Keep database entities and API models separate.

## Decision Outcome

Specmorrow modules SHALL use the N-tier package structure: `api`, `entity`, `repository`, and `service`. Configuration remains in the existing infrastructure configuration packages; module event and security code use the existing module boundaries where needed.

* REST controllers SHALL be concrete `@RestController` classes named `*Controller` in the `api` package and use `@Validated`.
* Business operation classes SHALL be concrete `@Service` classes named `*Service`, one mutation service and one query service per aggregate, following sp-004.
* Persistence interfaces SHALL extend `JpaRepository`, be named `*Repository`, live in `repository`, and use `@Repository`.
* Bean mapping between persistence and API models SHALL use MapStruct mappers named `*Mapper` in `mapper`. Configure MapStruct to fail on unmapped target properties; any ignored target follows sp-007.
* Each service class SHALL be transactional. Read-only operations SHALL use `@Transactional(readOnly = true)`.
* REST responses SHALL use API DTOs; JPA entities SHALL NOT cross the API boundary.
* Handwritten `@RequestMapping` declarations SHALL only appear on `@RestController` or `@FeignClient` types. Method-level mappings generated on the OpenAPI `*Api` interfaces are an allowed generator output and SHALL be implemented by a concrete `*Controller` annotated with `@RestController`.
* Exceptions crossing application boundaries SHALL be specific exception types named `*Exception`; generic `Exception` SHALL NOT be thrown.

An injection style is not decided here: it does not specify an injection style, and Specmorrow's current instructions on field injection and `@RequiredArgsConstructor` require a separate clarification.

## Consequences

* New and touched modules follow one Spring structure while retaining the selected Specmorrow package names.
* Some existing project code needs incremental alignment, including explicit repository annotations and MapStruct mapping.
* These conventions are adopted for Specmorrow; other organizations' proposals are not treated as Specmorrow decisions.

## Links

* [sp-004: Service decomposition](sp-004-mutation-and-query-services.md)
* [sp-014: Modular monolith](sp-014-modular-monolith.md)
* [sp-007: MapStruct ignore rationale](sp-007-mapstruct-ignore-requires-comment.md)
