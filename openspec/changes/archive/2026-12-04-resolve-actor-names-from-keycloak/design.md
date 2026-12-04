# Design

## Context

Three review tables store a name next to the actor's subject. `ReviewActors.displayName` takes it from the caller's JWT (`name`, then `preferred_username`). The import takes it from Keycloak through `AccountDirectory.displayName`. Reads return the stored name, or the subject when none was stored (records from before 2026-10-18).

`AccountDirectory` already resolves a subject to "first last", or the username when there is no name, through `KeycloakAdminClient.user`. Spring Cache with Caffeine is configured (`CacheConfiguration`, 1 hour expiry, 10 000 entries). Its default `UserKeyGenerator` keys entries per caller, so a shared cache must set an explicit key.

## Goals / Non-Goals

**Goals:**
- Store only subjects on review records.
- Return the current account name wherever an actor is returned today, with no change to API shapes.
- Keep reads working when Keycloak is slow, down or has no such account.

**Non-Goals:**
- Renaming `author`, `requested_by` or `decided_by`.
- `external_actor_name` and `external_reviewer.name`. These are names from the external tool, not copies of account names, and sp-030 requires them.
- Names elsewhere (project members, accounts), which are already read from Keycloak.

## Decisions

1. **One cached lookup in the account module.** Add `AccountDirectory.nameOrSubject(subject)`. It returns the display name, or the subject when Keycloak has no such account. It is cached as `@Cacheable(cacheNames = "account-names", key = "#accountId")`. The explicit key shares entries across callers. A name is not caller-specific, and callers only see actors on records they may already read. A missing account is cached like a name. A failed Keycloak call throws and is not cached, so recovery shows up on the next read. `displayName` stays uncached, because the import's account validation needs a fresh answer.
   The review module's `ReviewActors.resolver()` catches a failed call and returns the subject. It logs only the exception class, never the subject.
   - Rejected: listing every user with `KeycloakAdminClient.users()` (`max=1000`). It loads accounts that no record references and silently truncates.
   - Rejected: keep storing names and refresh them on login. This keeps stale copies and adds a write path to immutable events.

2. **Resolve once per response.** Each response gets one `ReviewActors.resolver()`, which memoizes subjects, so a failing Keycloak costs one call per actor, not one per row. Internal callers of `ReviewSummaries.summaries` get subjects only. `ReviewSummaries.named` fills in names for the summary, baseline and record-decision responses. Stored idempotent responses keep subjects, and a replay is named again. A page with 10 reviewers makes at most 10 calls when the cache is cold, and none when it is warm.

3. **Drop the columns in a new changeset `v1.8.xml`.** It drops `decided_by_name`, `requested_by_name` and `author_name` from the tables and their `_audit` tables. v1.7 is already applied locally, so editing it would break its checksum. The data is discarded. Every row still has its subject, so no name is lost that Keycloak cannot supply.

4. **Writes stop capturing names.** Replace the JWT-claim `ReviewActors.displayName` with the read-side resolver, and remove every `set...Name` call, including in `RequirementDecisionMutationService` and `ChangeRequestThreadMutationService`. The import preview keeps showing mapped account names through the same resolver.

5. **Contract.** No schema change. The description of `DecisionActorDto.displayName` becomes "Current account name; the subject when none can be resolved".

## Risks / Trade-offs

- [Keycloak unavailable] Reads show subjects instead of names, but they don't fail. The cache covers recently seen actors for up to 1 hour.
- [Rename lag] A rename shows up after at most 1 hour (cache expiry).
- [History] The audit trail no longer shows the name an actor had at the time. Accepted: the subject is the stable identity.
- [Irreversible migration] Dropping the columns deletes the stored names. Back up the database before deploying if the old names matter.
- [Admin API load] Each cold-cache read calls Keycloak's admin API, which needs the existing service-account credentials. There is no new credential path.
