# Verification

| Scenario | Check | Result |
| --- | --- | --- |
| Successful merge is released | Parsed the workflow YAML and asserted the `build → publish → release` dependency chain. Inspected the main release steps: tag tested SHA, publish the versioned image, then create the GitHub Release. | Pass locally; the first live release is only testable after merge. |
| Build checks fail | The `publish` job needs `build`, and `release` needs `publish`; GitHub Actions skips dependent jobs after failure. | Pass by workflow graph inspection. |
| Release metadata is missing or reused | Ran `scripts/check-release-version.sh` against a temporary Git repository with valid metadata, missing section, existing tag, and invalid version. | Pass: valid case accepted, three invalid cases rejected. |
| Versioned image publication fails | The GitHub Release step follows the image publication step in the same job. | Pass by workflow step-order inspection. |

`openspec validate auto-release-on-main` passed before archiving. `scripts/check-spec-conventions.sh openspec/specs/*/spec.md`, workflow YAML parsing and dependency assertions, the release preflight scenarios, and `./gradlew check` passed after the credential correction. The first `./gradlew check` attempt could not bind port 8081; rerunning with `POSTGRES_PORT=15432 KEYCLOAK_PORT=18081` passed twice (357 frontend tests and 39 OpenAPI operation integration-test names included). The first live release remains untested until this PR merges.

After archiving, `openspec validate service-distribution --type spec` passed. Repository-wide local `openspec validate --all --no-interactive` still fails on the unrelated `approve-specs-before-implementation` change, whose modified `SP-RV-0058` omits an existing scenario; this release change was validated separately before archiving. GitHub's PR spec check passed.
