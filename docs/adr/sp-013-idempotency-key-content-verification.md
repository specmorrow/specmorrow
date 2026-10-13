# ADR sp-013: Idempotency-key content verification via a shared claim service

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-13

Technical Story: every create/state-changing path in this service (project creation, OpenSpec import, review decision, comment creation, and activity recording) hand-rolled the
same three steps — look up an existing claim for the key, reserve a new one, replay or 409 on a race — independently, with no two copies quite identical. None of them compared the
retried request's content against what the key was first claimed under: a key reused with a *different*
body silently replayed the original result rather than being refused. This ADR introduces one shared claim service that fingerprints the whole submission via
`ContentFingerprint.sha256Hex(jsonMapper.writeValueAsString(...))` and reports a mismatch so the calling domain service can refuse it as `IdempotencyKeyReusedException`.

## Context and Problem Statement

`service-idempotency`'s drafted contract said a key match replays unconditionally, matching what every service here actually did — a soft accommodation of the gap rather than a
considered guarantee. A caller that reused a key with different content (a client bug, a copy-pasted key, a retried request built from stale state) got the *original* result back
with no indication anything was wrong. Separately, the eight claim/replay implementations had drifted into near-duplicates:
each defined its own `OPERATION` constant, its own `findByIdempotencyKeyAndOperation` /
`saveAndFlush` / catch-`DataIntegrityViolationException` dance, and its own null-key short-circuit.

How should this service both close the content-mismatch gap and stop re-deriving the same claim mechanics eight times, given specmorrow already centralizes every module's claims in
one shared `idempotency_key` table?

## Decision Drivers

* A key reused for different content should fail loudly (`409`), not replay silently — the cheapest thing that separates a legitimate retry from a client bug.
* Reduce the duplicated claim/replay boilerplate across the eight call sites without forcing every call site into a shape that doesn't fit it.
* Fit the service's own architecture: one shared `idempotency_key` table across modules, with the fingerprint stored alongside the claim rather than on each domain entity.
* No behavioral-compatibility concern to weigh: this service has no live API or database consumers yet, so tightening the contract carries no migration cost for existing callers.

## Considered Options

* A shared `IdempotencyClaimService.claim(key, operation, fingerprint)` collapsing check-and-claim into one call, with the fingerprint stored on the shared `idempotency_key` row
  (chosen)
* Per-entity `contentFingerprint` columns, duplicating claim metadata across domain entities
* Leave the content-mismatch gap open; only deduplicate the claim/replay boilerplate
* Status quo: keep both the duplication and the gap

## Decision Outcome

Chosen option: **a shared `IdempotencyClaimService`**, with the content fingerprint stored once on the shared `idempotency_key.content_fingerprint` column rather than per domain
entity — this service already puts every module's claims in one table, so the fingerprint that verifies a claim belongs there too, not scattered across eight entities that would
each need their own migration.

1. `IdempotencyClaimService.claim(idempotencyKey, operation, contentFingerprint)` SHALL be the only way a create/state-changing path resolves an `Idempotency-Key`. It SHALL return
   a `Claim` record telling the caller whether this is a replay and, either way, the id to stamp onto the caller's own entity.
2. When the key matches a previously claimed row, `IdempotencyClaimService` SHALL compare the two fingerprints and report the result via `Claim.contentMismatch()` — it SHALL NOT
   throw on a mismatch itself. The caller MUST resolve and scope-check the replay target FIRST (its existing project-access filter, throwing its own ref-free `404` on a mismatch
   there) and only consult
   `contentMismatch()` — throwing `IdempotencyKeyReusedException` (`409`) — once that scope check has passed. This ordering is load-bearing, not stylistic:
   `IdempotencyClaimService` is domain-blind and cannot tell "the caller's own retry with different content" (a `409`) from "a key reused for someone else's resource, which happens
   to also have different content" (a `404`, same as any scope mismatch). Throwing on mismatch before scope is known would turn the `409`
   into a disclosure oracle — a caller who reuses or guesses another party's key would learn the key exists (a distinguishable `409`) instead of getting the same `404` an unused
   key produces. A `null` fingerprint on either side SHALL skip the comparison and replay — this is how an operation opts out (see point 5).
3. The fingerprint SHALL be `ContentFingerprint.sha256Hex(jsonMapper.writeValueAsString(request))`
   — the whole request, not an enumerated field list — for every operation whose request body carries no PII. `ProjectService` uses the keyed HMAC-SHA256 variant instead
   (`RequirementAnchorService.hmacHex`, reusing its already-validated pepper), because its request embeds the same raw project detail (`projectName`, `repositoryName`) `hash()`
   already keys — an unkeyed digest over that content would be a dictionary-attack surface (service-persistence:
   "A fingerprint containing low-entropy PII ... SHALL use HMAC-SHA256 with a secret pepper").
4. This is a distinct mechanism from each domain's own content-based duplicate detection (`project.sha256`, `review.sha256`, the change `duplicate_hash`): those reject a *second,
   different* submission that happens to describe the same real-world transaction, using a curated, business-meaningful field subset. The idempotency fingerprint instead verifies
   that a *retry under one key* is byte-for-byte the same request, so it deliberately hashes everything. The two mechanisms stay independent and are not allowed to substitute for
   each other.
5. `ActivityService` passes `contentFingerprint = null` and does not adopt content verification: its replay contract is not "same content back" — activity recording is an
   append-oriented operation whose retry may contain a new event payload by design. Whole-payload comparison would wrongly refuse that as reuse.
6. `OpenSpecImportService` does NOT use `IdempotencyClaimService.claim()` for a remote synchronization that is deliberately split into fetch and persist phases. The existing-key
   check runs before the GitHub call and the claim is written only after the remote change has been accepted; collapsing them would reserve a claim before the import is known to
   succeed and could orphan it on a failed synchronization. It keeps talking to `IdempotencyKeyRepository` directly, reusing `IdempotencyKeyReusedException`/
   `ConcurrentIdempotentRequestException` for the same outcomes.
7. The claim is taken as early as authorization allows — right after the operation's own authorization check, before further business validation — for every migrated call site,
   replacing each service's previous validate-then-claim ordering. A later refusal in the same
   `@Transactional` method rolls the claim back with it, so a corrected retry under the same key still runs as a new request.

#### Migration

Existing code needs no migration beyond the schema change: `idempotency_key.content_fingerprint`
is a new nullable column (`v1.22.xml`), so every pre-existing row simply has no fingerprint to compare and continues to replay unconditionally, same as before this change. No API
consumer exists yet for this service, so there was no compatibility constraint to design around.

### Positive Consequences

* A key reused for different content is now a detectable client bug (`409
  IdempotencyKeyReusedException`) on every operation where "same content back" is the actual contract, closing the gap `service-idempotency`'s drafted spec had quietly accepted.
* Seven of eight call sites (all but the fx module's split-transaction pair) dropped their own
  `claimIdempotencyKey`/existing-lookup boilerplate in favour of one shared call — net fewer lines, one place to fix a claim-mechanics bug instead of eight.
* `IdempotencyClaimService` is unit-tested once, directly, rather than only indirectly through eight domain services each re-proving the same claim/race/replay behaviour.

### Negative Consequences

* Two idempotency code paths now exist — the shared service for seven operations, and
  `OpenSpecImportService`'s own hand-rolled two-phase check for the remaining path — which a reader has to learn are deliberately different, not an inconsistency. Mitigated by the
  javadoc cross-links on both classes and this ADR.
* `ActivityService`'s opt-out (`contentFingerprint = null`) means a client that reuses an activity key with a different but structurally valid event payload still gets processed
  rather than refused — accepted because activity recording is append-oriented, not a gap this change was meant to close.
* Every migrated create path now claims (or replays) before its own business validation runs, instead of after — a stricter ordering than some call sites had before. A malformed
  request still fails fast: validation errors thrown after the claim still roll the transaction, and the claim, back.
* Because `IdempotencyClaimService` cannot throw on a content mismatch itself (point 2), each of the six migrated domain services must remember to check `Claim.contentMismatch()`
  itself, in its own
  `replay()`, after its own scope filter — a step the shared service cannot enforce mechanically. A new call site that skips this check would silently fall back to unconditional
  replay rather than loudly failing, which is the failure mode this ADR exists to close. Mitigated by every migrated
  `replay()` carrying the same one-line check plus a cross-reference to this ADR, and by
  `ActivityService`'s deliberate omission (point 5) being spelled out rather than silent.

## Pros and Cons of the Options

### A shared `IdempotencyClaimService`, fingerprint on the shared table (chosen)

* Good, because it fixes the content-mismatch gap and the boilerplate duplication in one change.
* Good, because storing the fingerprint on the already-shared `idempotency_key` row needs one migration, not one per domain entity.
* Bad, because the one call that combines check-and-claim doesn't fit every call site (fx module), so it isn't a single mechanism used everywhere without exception.

### Per-entity `contentFingerprint` columns

* Good, because each domain entity keeps its retry fingerprint next to its own state.
* Bad, because it requires a migration per domain entity (eight) instead of one shared column, and scatters a concept — "is this a retry of the same request" — across entities
  whose own columns otherwise describe business state, not claim bookkeeping.

### Leave the content-mismatch gap open; only deduplicate the claim/replay boilerplate

* Good, because it is the smaller change, and was the option already scoped before this ADR.
* Bad, because it leaves the exact behaviour the earlier audit flagged: a reused key with different content still silently replays the wrong result, with no signal to the caller
  that anything is wrong.

### Status quo: keep both the duplication and the gap

* Good, because it is free today.
* Bad, because every new create path added to this service would repeat the same boilerplate and inherit the same silent-replay gap, compounding both problems.

## Links

* Implements the corrected `service-idempotency` spec (`openspec/specs/service-idempotency/spec.md`
  "A key match replays the original outcome") and extends `service-persistence`'s shared claim mechanism (`openspec/specs/service-persistence/spec.md` "State-changing operations
  share durable idempotency claims").
* Project creation, OpenSpec import, and review decisions already require idempotent state changes before this change; this ADR is what makes the "different content" half of that
  contract real everywhere except activity recording.
* The fingerprinting and shared-claim behaviour are defined by this ADR and the linked OpenSpec requirements; no external service dependency or precedent is required to implement
  them.
