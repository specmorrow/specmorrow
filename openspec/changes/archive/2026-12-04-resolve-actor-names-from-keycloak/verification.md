# Verification

## Traceability

| Scenario | Test |
|---|---|
| SP-RV-0007 Read attribution of a current decision | `ListChangeReviewsTest` "Should attribute the current outcome to the member who recorded the latest decision" (Keycloak name, not the JWT claim) |
| SP-RV-0007 Latest decision is attributed | same test |
| SP-RV-0007 Pending requirement has no attribution | same test (`requirements[1]`) |
| SP-RV-0007 Decision recorded before display names were captured | `ListChangeDecisionHistoryTest` "Should return every decision newest first…" (owner without an account returns the subject); legacy rows lose the column in v1.8 and resolve like any other |
| SP-RV-0007 Renamed member | `ListChangeReviewsTest` "Should return the current account name after the deciding member is renamed" |
| SP-RV-0007 Account without a name | `ListChangeReviewsTest` "Should return the subject as the name when Keycloak cannot be reached"; `AccountDirectoryTest` missing account; `ReviewActorsTest` |
| SP-RV-0007 record-decision response | `RecordRequirementDecisionTest` (owner without an account returns the subject) |
| SP-RV-0008 audit trail names | `ListChangeDecisionHistoryTest` (stubbed "Ada Lovelace" wins over JWT claim "Token Name") |
| SP-RV-0013 Display duplicate names and missing actors | `analytics-aggregation.spec.ts` (unchanged: groups by subject and uses the returned `displayName`) |
| SP-RV-0013 other scenarios | existing analytics frontend tests, unchanged |
| SP-C-0004 Reply to a thread | `ReplyToChangeRequestThreadTest` "Should append the reply with its member and time…" (author name "Grace Hopper" from Keycloak) |
| SP-C-0004 Blank reply / Thread from another source | existing `ReplyToChangeRequestThreadTest` cases |
| Imported decisions name the mapped account | `ImportDecisionsTest` ("Ada Lovelace", reply author "Grace Hopper") |
| Shared cache, failures not cached | `AccountDirectoryTest` |

## Checks (2026-10-19)

- `openspec validate resolve-actor-names-from-keycloak --strict`: valid.
- `./gradlew check integrationTest verifyGeneratedOpenApi`: BUILD SUCCESSFUL; 137 unit tests and 148 integration tests, 0 failures.
- `npm test`: 206 passed. `npm run build`: complete, with pre-existing budget warnings only.

## ADR compliance

- sp-001: new tests use `@DisplayName` with Arrange/Act/Assert. The unit-test config is not `@Configuration`, so the integration context does not scan it.
- sp-014: review calls `AccountDirectory` in the account module's base package.
- sp-015: contract change is a description only; generated code synced and verified.
- sp-017: Keycloak stays the identity source; no new credential path.
- sp-030: `external_actor_name` kept.
- sp-032: proposed; implements its decision. Acceptance pending (task 1.1).
