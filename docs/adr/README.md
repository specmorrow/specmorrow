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
