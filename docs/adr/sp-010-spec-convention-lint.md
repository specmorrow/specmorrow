# ADR sp-010: Spec conventions (sidebar_label, requirement IDs) are enforced by a pre-commit lint, not by review

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-13

Technical Story: sp-009 introduced `SP-<prefix>-NNNN` requirement ids, and the Docusaurus portal needs a `sidebar_label` frontmatter key on every
`openspec/specs/<capability>/spec.md` (otherwise the sidebar falls back to the body's `# <Name> Specification` H1, showing the redundant word
"Specification" in the menu). Neither convention is enforced today: sp-009 explicitly deferred it ("not enforced by a test today ... until/unless a lint step is added later"), and
in the same session both conventions already drifted twice — a new spec file created without `sidebar_label`, and an in-progress `SP-X` numbering pass sitting uncommitted got
tangled into an unrelated commit. Review-only enforcement demonstrably doesn't hold.

## Context and Problem Statement

`opsx:sync`/`opsx:propose`/`opsx:archive` are shared Claude Code commands (not owned by this repo — they come from an installed plugin/skill package), so their instructions cannot
be edited here to bake in repo-local conventions. The `openspec` CLI itself also has no concept of `sidebar_label` or
`SP-X-NNNN` (verified against `@fission-ai/openspec`'s `spec-structure.js`/`validator.js`: it only parses `## Requirements` / `### Requirement:` headers and checks for SHALL/MUST
wording). How does this repo guarantee both conventions hold on every spec file, regardless of whether a human, an
`/opsx:*` command, or an unrelated edit touched it?

## Decision Drivers

* Enforcement must not depend on which tool touched the file — a human edit, `/opsx:sync`, or a future agent all need to trip the same check.
* No new build-time tooling beyond what's already wired: this repo already runs `pre-commit` on every commit (`.pre-commit-config.yaml`).
* Fast — a markdown pattern check, not a full parse or a JVM/Gradle round-trip.
* Convenience layer (auto-fix) is worth adding on top of the hard gate, since Claude does most of the day-to-day spec editing here — catching the miss immediately is cheaper than a
  failed commit.

## Considered Options

* A local `pre-commit` hook script, backed by a repo-local Claude Code skill for auto-fix
* A Gradle task / ArchUnit-style Java test scanning `openspec/specs/**/spec.md`
* Status quo: review-only enforcement

## Decision Outcome

Chosen option: **a local `pre-commit` hook script, backed by a repo-local Claude Code skill**.

1. The capability -> prefix registry SHALL live in exactly one machine-readable file,
   `openspec/spec-prefixes.conf` (one `<capability>=<prefix>` line per numbered capability; a capability absent from the file is unnumbered/technical). sp-009's table remains the
   human-readable rationale/registry for RFP and documentation purposes, but is not read by any tooling — it SHALL be kept in sync with the config file by hand when either changes.
2. `scripts/check-spec-conventions.sh` SHALL run as a local `pre-commit` hook (`.pre-commit-config.yaml`, id `spec-conventions`) against every staged
   `openspec/specs/*/spec.md`, reading the registry from `openspec/spec-prefixes.conf` (or
   `$SPEC_PREFIXES_CONF` if set), and SHALL fail the commit if:
    - the file lacks a `sidebar_label:` frontmatter key, or
    - any `### Requirement:` heading in a registry capability lacks a `` `<PREFIX>-NNNN` `` id, or that id collides with another requirement's id in the same file.
3. `.claude/skills/spec-conventions/SKILL.md` (repo-local, triggers on `/opsx:sync`,
   `/opsx:propose`, `/opsx:archive`, or any edit touching `openspec/specs/`) SHALL run the same check and auto-fix both gaps — add the missing frontmatter, assign the next
   sequential id — before the commit is ever attempted, reading the same config file rather than embedding its own copy of the registry. The pre-commit hook is the hard gate; the
   skill is the convenience layer that keeps the gate from firing in normal use.
4. Neither the script nor the skill hardcodes a capability list or prefix — both, and the whole mechanism, are portable to another repo by dropping in its own
   `openspec/spec-prefixes.conf`.

### Positive Consequences

* Catches drift regardless of which tool (or lack of one) touched the file.
* No JVM/Gradle involvement for a docs-only check — pure bash, runs in milliseconds.
* The skill turns "remember to run the checker" into "Claude runs it as part of the normal
  `/opsx:sync` flow", so the hard gate rarely fires in practice.

### Negative Consequences

* Bash script has no unit test of its own (kept deliberately small, ~50 lines) — a bug in the checker itself is only caught by someone noticing a false pass/fail.
* sp-009's markdown table and `openspec/spec-prefixes.conf` are still two files (one prose, one machine-readable) — nothing fails loudly if a new capability is added to one and not
  the other, though only the `.conf` file affects enforcement.
* macOS ships bash 3.2 (no associative arrays) — the script reads the registry via `grep`/`cut`
  against the config file rather than loading it into a map, which is the portable option without depending on a newer bash or a different language runtime.

## Pros and Cons of the Options

### A local pre-commit hook script, backed by a Claude Code skill (chosen)

* Good, because it uses infrastructure already wired into every commit.
* Good, because the skill makes the common case (Claude editing specs) self-correcting, not just gated.
* Bad, because sp-009's prose table and the `.conf` file are two representations of the same registry, with no automated cross-check between them.

### A Gradle task / ArchUnit-style Java test

* Good, because it would live next to this repo's other mechanical tests (`ModulithTest`,
  `ArchUnitTest`) and run in CI the same way.
* Bad, because it only runs on `./gradlew build`/`test`, not on every commit — a violation could sit in the working tree or even get pushed before CI catches it.
* Bad, because it's markdown/text scanning shoehorned into a JVM test for no architectural reason — disproportionate machinery for a five-line regex check.

### Status quo: review-only enforcement

* Good, because it's zero effort today.
* Bad, because it already failed twice in one session — the exact gap this ADR closes.

## Links

* Extends [sp-009](sp-009-requirement-id-numbering.md), which explicitly deferred this enforcement step ("a future ADR can add an ArchUnitTest-style or a markdown-lint check").
* Governs `openspec/specs/**/spec.md` convention enforcement only. Does not change `/opsx:sync`,
  `/opsx:propose`, or `/opsx:archive` themselves (external, not owned by this repo), and does not change the OpenSpec change/delta workflow — a delta spec under
  `openspec/changes/<name>/specs/`
  is not covered; ids and frontmatter land once a sync/archive merges it into `openspec/specs/`.
