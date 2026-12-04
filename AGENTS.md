# Specmorrow contributor guidance

## Source of truth

- Behaviour is defined in `openspec/specs/<capability>/spec.md`.
- Proposed changes live in `openspec/changes/<change-name>/` and are archived after implementation.
- Architectural decisions live in `docs/adr/` and use the `sp-` prefix.
- The service-level specifications in `openspec/specs/service-*` apply to every implementation unless a later ADR explicitly changes them.

## Workflow

1. Explore the existing code and applicable specs before changing behaviour.
2. Create an OpenSpec change containing proposal, design, specs, and tasks.
3. Implement only after the change is agreed and the relevant requirements are explicit.
4. Verify the implementation against the scenarios, then archive the completed change.
5. Add or update an ADR when a decision affects repository-wide architecture or conventions.

## Mandatory ADR compliance

- Treat every accepted `docs/adr/sp-*.md` decision as normative for all implementation and test changes. Before editing, identify and read the applicable ADRs, including linked ADRs, and include them in the work plan.
- For behaviour changes, trace every affected OpenSpec scenario to a test at the appropriate layer. HTTP/API scenarios require endpoint-level tests under `src/itest`; service-only tests are supplementary and do not replace them.
- Before considering work complete, run `openspec validate <change>` and the relevant tests. Also run `./gradlew check` for backend changes, `./gradlew integrationTest` for API or persistence changes, and `npm test` plus `npm run build` for frontend changes. `./gradlew check` verifies that every OpenAPI operation has a same-named integration-test class and nested display name. If a required check cannot run, state why and leave the work unverified.
- End every implementation report with an **ADR Compliance** summary naming the ADRs checked, any violations or exceptions, and the validation performed. Do not claim repository-wide compliance without an explicit audit.

## Repository conventions

- Keep changes small and use existing Gradle/JUnit conventions.
- Do not put secrets, personal data, or generated build output in the repository.
- Keep `openspec/spec-prefixes.conf` and the requirement-ID registry ADR in sync.
- New numbered requirements use the capability prefix and an append-only four-digit ID.
