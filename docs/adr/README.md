# Architecture decision records

ADRs document decisions that affect the structure, behaviour, or contribution conventions of Specmorrow. Every ADR uses the format `sp-NNN-short-title.md` and its title starts with
the same
`ADR sp-NNN` identifier. All contain status, deciders, date, context, decision, and consequences.

OpenSpec is the source of truth for implementable behaviour. ADRs explain why the repository uses a particular structure or constraint; they do not replace capability
specifications.

## Required compliance review

All accepted ADRs are normative. For each change, contributors must identify the applicable ADRs before implementation, follow them in code and tests, and include an ADR Compliance
summary when reporting completion. Behaviour changes must map every affected OpenSpec scenario to a test at the appropriate layer. HTTP/API scenarios require endpoint-level tests in
`src/itest`; service-level tests are supplemental. Before archiving an OpenSpec change, run `openspec validate <change>` and the relevant test suites. A skipped check or unresolved
deviation must be reported explicitly; it is not a passing compliance result.

For a repository-wide verification run `openspec validate --all --no-interactive`, `./gradlew check`, `./gradlew integrationTest`, and, when frontend files are in scope, `npm test` and
`npm run build` from `frontend/`. These checks complement the manual review of each applicable ADR; passing them alone does not prove every decision is satisfied.


## Additional conventions adopted locally

Applicable shared engineering conventions have been adopted as Specmorrow ADRs: [sp-018](sp-018-spring-application-conventions.md), [sp-019](sp-019-api-access-and-identifiers.md), [sp-020](sp-020-soft-deletion-and-entity-history.md), [sp-021](sp-021-staged-schema-removal.md), [sp-022](sp-022-full-version-pinning.md), [sp-038](sp-038-requirements-state-business-behaviour.md), [sp-039](sp-039-transactional-outbox.md), and [sp-040](sp-040-final-locals-and-parameters.md). Where guidance conflicts with Specmorrow's accepted architecture, the local ADR records the Specmorrow-specific decision (for example, PostgreSQL in sp-016 and N-tier packages in sp-018).

## Repository-specific decisions

* [sp-025: GitHub App connections and immutable project source snapshots](sp-025-github-app-project-source-snapshots.md) records the GitHub credential boundary, project binding, and snapshot persistence approach.
* [sp-026: GitHub PR change provenance and scheduled discovery](sp-026-github-change-pr-discovery.md) is proposed for the PR discovery change; it has not been marked accepted.
* [sp-027: The ADMIN role grants access to and management of every project](sp-027-admin-role-grants-project-access.md) lets administrators read and manage every project, makes membership admin-only, and keeps decisions member-only.
* [sp-028: Snapshots keep each archived change's prior baseline from Git history](sp-028-snapshot-prior-baselines-from-git-history.md) amends sp-025 so syncs also store the baseline spec each archived change replaced.
* [sp-029: Acquire snapshot source and history through a private bare Git cache](sp-029-git-backed-source-acquisition.md) amends sp-025 rules 3 and 4 and sp-028's acquisition rules so source and history come from a private bare Git cache.
