---
name: openspec-conventions
description: Apply the Specmorrow OpenSpec conventions when citing, writing, changing or checking a requirement, an OpenSpec change, a delta spec or a requirement ID. Use for anything under openspec/.
license: MIT
metadata:
  author: Specmorrow
  version: "1.0.0"
---

# OpenSpec conventions

Behaviour is defined in `openspec/specs/<capability>/spec.md`. The `service-*` specs apply to every implementation. Cite requirement IDs, not descriptions.

## Layout

- A main spec starts with `sidebar_label:` frontmatter.
- A proposed change lives in `openspec/changes/<change-name>/`: `proposal.md`, `design.md`, `tasks.md` and delta specs under `specs/<capability>/spec.md`. A delta groups requirements under `## ADDED Requirements`, `## MODIFIED Requirements`, `## REMOVED Requirements` or `## RENAMED Requirements`.
- Implement a change only after it is agreed. Archive it once the implementation is verified against its scenarios.

## Requirement IDs (sp-009, sp-010)

- A requirement of a numbered capability is ``### Requirement: `<PREFIX>-NNNN` <title>``, for example `` `SP-P-0001` ``. NNNN is four digits, append-only and unique per spec.
- The capability to prefix registry is `openspec/spec-prefixes.conf` (`<capability>=<prefix>`). A capability that is not listed is unnumbered. Keep the registry and sp-009's table in sync.
- Requirement text uses SHALL or MUST. Every requirement has at least one `#### Scenario:`.

## Wording (sp-038)

The title, text and scenario steps of a new or changed requirement say what the system does and the outcome, in plain words.

- No HTTP verb, URL path, status code, header name, claim name, class name or operation name. Say "an administrator creates a project", "is refused", "the administrator role".
- The exact detail stays in the OpenAPI contract and the tests. A scenario may name an exact value once, in the step that needs it.
- A cross-reference says what the other rule is in words, not only its ID.
- Do not reword untouched existing requirements.

## Checks

- `scripts/check-spec-conventions.sh openspec/specs/*/spec.md` checks `sidebar_label`, requirement IDs and the wording of requirement titles in active changes.
- `openspec validate <change>` validates a change; `openspec validate --all --no-interactive` validates everything.

## Data

No secrets, credentials or personal data in specs, examples or scenarios. Use invented values.
