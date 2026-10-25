# ADR sp-032: Actor names are resolved from Keycloak when read, not stored

* Status: proposed
* Deciders: @mdasberg
* Date: 2026-10-19

Technical Story: OpenSpec change `resolve-actor-names-from-keycloak`. Review records kept a copy of each actor's display name next to the subject, and those copies went stale and could not be corrected on immutable decision events.

## Context and Problem Statement

`requirement_decision`, `change_request_thread` and `change_request_message` stored the actor's name, taken from the caller's token or, for imports, from Keycloak. Keycloak already owns account names (sp-017), and every record keeps the actor's subject. Should records keep their own copy of the name?

## Decision Drivers

* One source of truth for personal data, so a rename or erasure applies everywhere.
* Immutable decision events must not carry data that later needs correcting.
* Reads must keep working when Keycloak is slow or unavailable.

## Considered Options

* Keep storing the name captured when the record was written.
* Store names and refresh them when the account changes.
* Store only the subject and resolve the name from Keycloak when read, with a cache.

## Decision Outcome

Chosen option: "Store only the subject and resolve the name from Keycloak when read, with a cache". It removes the copies without adding a write path to immutable events.

* Records SHALL store the actor's subject and SHALL NOT store the actor's account name (`SP-RV-0007`, `SP-C-0004`).
* Reads SHALL resolve names through `AccountDirectory`, cached per subject across callers. A missing account or an unavailable Keycloak SHALL return the subject as the name and SHALL NOT fail the read.
* Names that are source data rather than copies of account names, such as an imported decision's external reviewer name (sp-030), are kept.

### Positive Consequences

* Renames show up everywhere, within the cache expiry.
* No personal name is held on review records.

### Negative Consequences

* The audit trail shows an actor's current name, not the name they had at the time.
* While Keycloak is unavailable, uncached actors are shown by subject.

## Links

* Relates to [sp-017: Keycloak resource server](sp-017-keycloak-resource-server.md)
* Relates to [sp-030: Administrators may import decisions attributed to members](sp-030-admin-imports-decisions-attributed-to-members.md)
