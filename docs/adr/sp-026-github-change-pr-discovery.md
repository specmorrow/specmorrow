# ADR sp-026: GitHub PR change provenance and scheduled discovery

* Status: proposed
* Deciders: @mdasberg
* Date: 2026-10-16

## Context and Problem Statement

ADR sp-025 defines immutable default-branch snapshots. OpenSpec changes in open PRs require separate provenance, lifecycle and decision scope; merging those sources into one baseline would misrepresent specifications already accepted on main. The service already provides JDBC-backed ShedLock and a scheduling toggle.

## Decision Drivers

* Discover PR changes without altering baseline specifications or GitHub state.
* Retain exact reviewed content and keep independent PR decisions isolated.
* Avoid duplicate scheduled work across service instances and manual requests.
* Preserve prior successful data when GitHub access or validation fails.

## Proposed Decision Outcome

1. Retain default-branch snapshots under sp-025. Persist PR imports separately, scoped to project, active binding, immutable repository identity, PR number and exact head SHA. Revisions and their files are immutable; metadata/lifecycle changes are audited under sp-020.
2. Publish complete PR collection generations only after full discovery and validation. Remote failure preserves the last successful generation with explicit stale/error state. Disconnect retains history and prevents stale in-flight publication.
3. Review anchors include source identity. A decision from one PR cannot apply to another PR or baseline solely because path/content hashes match. Unchanged sections within the same PR can retain decisions across head revisions.
   Discover touched active and archived change roots. An unambiguous archive move within one PR preserves the approval of an unchanged requirement. Baseline reads may display the original approval when the verified reviewed head merged into the tracked branch, its merge commit belongs to the requested snapshot, and the archived delta and baseline requirement match the reviewed text. Retain the source PR on that approval.
4. Discover open PRs every fifteen minutes through existing JDBC ShedLock using database time. Scheduled and manual discovery share per-binding locking and bounded execution shorter than lease lifetime; the existing scheduling toggle gates automatic triggers only. Exact trigger/deadline behavior is specified in the change's service-scheduling delta.
5. Use existing read-only GitHub App installation credentials, adding Pull requests: read permission. Keep Feign resilience, project authorization, external-reviewer redaction, contract generation and credential secrecy under existing accepted ADRs.

## Consequences

* PR collections and baseline snapshots have separate freshness/provenance in the UI and API.
* Operators must approve the additional read permission; inaccessible forks and rate limits remain visible import failures.
* Polling is eventually consistent and retained immutable PR revisions increase storage.
* No new scheduler dependency or lock table is introduced. Baseline synchronization remains manual.

## Links

* [Change proposal](../../openspec/changes/discover-github-change-prs/proposal.md)
* [Change design](../../openspec/changes/discover-github-change-prs/design.md)
* [sp-025](sp-025-github-app-project-source-snapshots.md)
* Amended by [sp-034](sp-034-github-app-approves-fully-approved-prs.md) (rule 5)
* Amended by [sp-035](sp-035-approve-specs-before-implementation.md) (rule 3)
* [sp-013](sp-013-idempotency-key-content-verification.md)
* [sp-016](sp-016-liquibase-postgresql.md)
* [sp-017](sp-017-keycloak-resource-server.md)
* [sp-019](sp-019-api-access-and-identifiers.md)
* [sp-020](sp-020-soft-deletion-and-entity-history.md)
* [Service scheduling](../../openspec/specs/service-scheduling/spec.md)
