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

sp-018 also fixes the constructor-injection style (amended 2026-12-08). Applicable shared engineering conventions have been adopted as Specmorrow ADRs: [sp-018](sp-018-spring-application-conventions.md), [sp-019](sp-019-api-access-and-identifiers.md), [sp-020](sp-020-soft-deletion-and-entity-history.md), [sp-021](sp-021-staged-schema-removal.md), [sp-022](sp-022-full-version-pinning.md), [sp-038](sp-038-requirements-state-business-behaviour.md), [sp-039](sp-039-transactional-outbox.md), and [sp-040](sp-040-final-locals-and-parameters.md). Where guidance conflicts with Specmorrow's accepted architecture, the local ADR records the Specmorrow-specific decision (for example, PostgreSQL in sp-016 and N-tier packages in sp-018).

## Repository-specific decisions

* [sp-025: GitHub App connections and immutable project source snapshots](sp-025-github-app-project-source-snapshots.md) records the GitHub credential boundary, project binding, and snapshot persistence approach.
* [sp-026: GitHub PR change provenance and scheduled discovery](sp-026-github-change-pr-discovery.md) defines where a PR change's content comes from and how open PRs are discovered on a schedule.
* [sp-027: The ADMIN role grants access to and management of every project](sp-027-admin-role-grants-project-access.md) lets administrators read and manage every project, makes membership admin-only, and keeps decisions member-only.
* [sp-028: Snapshots keep each archived change's prior baseline from Git history](sp-028-snapshot-prior-baselines-from-git-history.md) amends sp-025 so syncs also store the baseline spec each archived change replaced.
* [sp-029: Acquire snapshot source and history through a private bare Git cache](sp-029-git-backed-source-acquisition.md) amends sp-025 rules 3 and 4 and sp-028's acquisition rules so source and history come from a private bare Git cache.
* [sp-030: Administrators may import decisions attributed to members](sp-030-admin-imports-decisions-attributed-to-members.md) amends sp-027 so an administrator can import external decisions, each attributed to a mapped active member.
* [sp-031: Baseline requirements carry decisions, and imports read spec history on demand](sp-031-baseline-decisions-and-import-history-reads.md) amends sp-028 so baseline requirements take decisions and a decision import may read bounded spec history from the Git cache.
* [sp-032: Actor names are resolved from Keycloak when read, not stored](sp-032-actor-names-resolved-from-keycloak.md) drops stored display names from review records and resolves them through a cached `AccountDirectory` lookup.
* [sp-033: Administrators may carry imported decisions forward to current baseline text](sp-033-carry-forward-imported-baseline-decisions.md) amends sp-031 so an import switch can make the newest decision on earlier wording the current outcome, marked as carried forward.
* [sp-034: The GitHub App approves pull requests whose changes are fully approved](sp-034-github-app-approves-fully-approved-prs.md) amends sp-025 and sp-026 so the App, with `Pull requests: write`, submits one approval per PR head commit.
* [sp-035: Outcomes follow verified Git provenance, approvers gate approval, and a check run gates merging](sp-035-approve-specs-before-implementation.md) is proposed; it amends sp-026 and sp-034 so decisions follow merges and base commits recorded at sync, only approvers approve, the App approves only specification-only PRs, and an opt-in `Specmorrow requirements` check run needs `Checks: write`.
* [sp-036: The backend serves the Angular app, and one image is the distributable](sp-036-backend-serves-the-spa.md) bundles the app into the backend jar, serves its runtime configuration, and ships one Jib-built image without a web server.
* [sp-037: Keycloak is administered through a realm-scoped service account, and the distribution may use an existing Keycloak](sp-037-realm-scoped-keycloak-administration.md) amends sp-017 and sp-036 so the admin API uses a client-credentials service account in the app realm, and the bundled Keycloak becomes a Compose profile.
* [sp-041: MCP tools are a tool contract outside OpenAPI, with one write: a change pull request](sp-041-mcp-tool-contract.md) records the MCP tool contract, its tests and access rules, and the GitHub App opening a change pull request (amends sp-025 rule 3 and sp-034 rules 1 and 5).
* [sp-042: Successful main builds cut versioned releases](sp-042-automatic-main-releases.md) records the Gradle release, tag-image publishing and GitHub Release workflow.
* [sp-043: A mutation service resolves a record a request names before mapping](sp-043-resolve-referenced-record-before-mapping.md) is proposed; the service looks the record up, and the MapStruct mapper takes it as a second source parameter instead of a `toBuilder()` fix-up.
* [sp-044: Integration tests go through the API and roll back; a mapper is never mocked](sp-044-integration-tests-go-through-the-api-and-roll-back.md) is proposed; it asks for rolled-back `@Transactional` integration tests that assert on stored entities after the API call, and for service tests that use the generated mapper.
* [sp-045: A closed set of values is an enum in the OpenAPI contract](sp-045-closed-value-sets-are-contract-enums.md) is proposed; it keeps type, category and status sets in the contract, not in `@ConfigurationProperties`.
* [sp-046: Uniqueness is enforced by a database constraint, not by a check before the write](sp-046-uniqueness-is-enforced-by-the-database.md) is proposed; it names the constraint as the only uniqueness check, with a get-or-create exception, and bans `saveAndFlush` to surface violations.
* [sp-047: The release commit is made on main after the merge](sp-047-release-commit-on-main.md) supersedes sp-042: a GitHub App commits the version and changelog after each merge.
