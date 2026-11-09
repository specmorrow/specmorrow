# Proposal

## Why

Review records store each actor's display name next to their Keycloak subject: `requirement_decision.decided_by_name`, `change_request_thread.requested_by_name` and `change_request_message.author_name`. The copy goes stale when someone renames, and immutable decision events cannot be corrected or erased. Keycloak is already the source of names, and the subject is enough to look a name up when the record is read.

## What Changes

- Review records store only the actor's subject. The three name columns and their audit columns are dropped.
- Summaries, record responses, the decision audit trail, thread listings and replies resolve display names at read time from Keycloak, through `AccountDirectory`, with a shared cache.
- When Keycloak has no such account or cannot be reached, the subject is returned as the display name, as it already is for records without a captured name.
- The import keeps `external_actor_name` (sp-030), the reviewer name as written in the external tool. It is source data, not a copy of an account name.
- API contracts keep their shape. `DecisionActorDto.displayName` is documented as the current account name.

## Capabilities

### New Capabilities

### Modified Capabilities
- `review`: `SP-RV-0007` returns the current account name instead of the name captured when the decision was recorded; `SP-RV-0013` groups names by subject using the current account name.
- `comment`: `SP-C-0004` records only the replying member's subject; names are resolved when threads are read.

## Impact

- Liquibase: drop `decided_by_name`, `requested_by_name`, `author_name` from the tables and their `_audit` tables. Existing names are discarded.
- Backend: `RequirementDecision`, `ChangeRequestThread`, `ChangeRequestMessage`, `ReviewActors`, `RequirementDecisionMutationService`, `ChangeRequestThreadMutationService`, `ChangeRequestMessageWriter`, `RequirementDecisionQueryService`, `ChangeRequestThreadQueryService`, `AccountDirectory`.
- OpenAPI: description of `DecisionActorDto.displayName` only; no generated-type change.
- Keycloak admin API: read calls on review reads, bounded by the cache.
- Frontend: none expected; it already renders `displayName`.
- ADR: new `sp-032` (actor names are resolved from the identity provider, not stored).
