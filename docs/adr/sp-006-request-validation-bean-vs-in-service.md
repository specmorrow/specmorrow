# ADR sp-006: Request validation: generated bean-validation vs in-service accumulation, chosen per module

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-13

Technical Story: The service now has two ways to validate request bodies — generated bean-validation on the DTO and in-service accumulation — and they are not interchangeable.
Turning bean-validation on service-wide silently breaks a module that relies on in-service accumulate-all-errors. This ADR records which validation style a module SHOULD use and
why the choice is per-module.

## Context and Problem Statement

Two validation styles now exist in the service:

1. **Generated bean-validation** — `@NotNull`/`@Size`/`@Pattern`/`@DecimalMin` emitted onto the generated DTOs from the OpenAPI schema, enforced by `@Valid @RequestBody` on the
   `@Validated` controller before the service is reached. (Enabled by hoisting field constraints out of the `{{#lombok.Data}}` gate in the custom `lombokAnnotation.mustache`; see
   the OpenSpec-import change.)
2. **In-service validation** — the service method inspects the request, accumulates every failure into a list, and throws one exception carrying an `errors[]`
   `application/problem+json` body (per `service-error-handling`). This is what `review` does (`ValidationService`).

They interact badly. Bean-validation runs at the controller and **short-circuits** before the service, so a request that trips a DTO `@NotNull` never reaches the in-service
accumulator. A module whose contract is "report ALL failures together" — where some failures are DTO-level (missing field) and others are cross-field or format checks only
expressible in code (for example, a repository owner/name pair) — cannot produce a single accumulated `errors[]` once bean-validation is on: the DTO checks fire first and stop the
request. `review`'s `CreateProjectValidationTest` (4 accumulated mixed messages) is unsatisfiable under bean-validation.

How should a module choose, and can bean-validation be a service-wide default?

## Decision Drivers

* Do not silently break an existing module's error contract when a new module opts into a different style.
* Keep the OpenAPI schema meaningful as the source of truth where the style allows it.
* Accept that some rules (cross-field, type-conditional, decimal scale) are not expressible in the schema this generator supports.

## Considered Options

* Per-module choice (bean-validation for modules whose rules are schema-expressible; in-service for modules that need accumulate-all / type-conditional validation).
* Service-wide bean-validation (migrate every module, including review, to `@ConstraintValidator`s + custom messages).
* Service-wide in-service validation (never mark request-body properties `required` in the schema).

## Decision Outcome

Chosen option: **per-module choice**.

* A module MAY use generated bean-validation when its request rules are expressible in the OpenAPI schema (presence, length, pattern, numeric bounds). It then adds a
  `handleMethodArgumentNotValid` override in its module `@RestControllerAdvice` to render failures as the standard `errors[]` `problem+json`. Rules the schema cannot express
  (cross-field, decimal scale — `multipleOf` does not map to `@Digits`) stay in a thin in-service check. This is what `validation` does.
* A module that must accumulate DTO-level and type-conditional failures together, or whose validation is conditional on another field, SHALL keep in-service validation and SHALL
  NOT mark those request-body properties `required` in the schema (a `required` marker generates `@NotNull`, which would short-circuit the accumulator). This is what `review` and
  `review` do; their request schemas carry no `required` list on the accumulated fields.
* Bean-validation SHALL NOT be turned on service-wide as a default. Migrating an accumulate-style module is a deliberate, separately-verified change (class-level
  `@ConstraintValidator` for conditional rules, custom messages, rewritten tests), never a side effect of another module enabling it.

### Consequences

* Good, because a new module gets schema-driven validation without disturbing project/review.
* Good, because the incompatibility is stated once instead of rediscovered per module.
* Bad, because two validation styles coexist; a reader must check which a module uses.
* Bad, because a `required` marker being absent from project/review request schemas is load-bearing (it prevents `@NotNull`), which is non-obvious — noted here and in the schema
  descriptions.

## Notes

* The generator emits no field validation at all unless the constraints are hoisted out of the `{{#lombok.Data}}` gate in `lombokAnnotation.mustache` — the `{{#lombok.Data}}`
  mustache flag is false because `@lombok.Data` is supplied via `additionalModelTypeAnnotations`, not the generator's lombok option.
* `multipleOf` is not mapped to `@Digits`; `required`→`@NotNull`, `minLength/maxLength`→`@Size`, `pattern`→`@Pattern`.
