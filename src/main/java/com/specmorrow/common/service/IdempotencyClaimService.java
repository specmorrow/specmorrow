package com.specmorrow.common.service;

import java.time.Instant;
import java.util.Optional;

import com.specmorrow.common.entity.IdempotencyKey;
import com.specmorrow.common.exception.ConcurrentIdempotentRequestException;
import com.specmorrow.common.repository.IdempotencyKeyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resolves a caller-supplied {@code Idempotency-Key} into one of the three outcomes
 * service-idempotency defines: replay the original, refuse a content mismatch as a conflict, or
 * claim it as a new request. Every create/state-changing path in this service shares this one
 * method instead of hand-rolling its own claim-then-check dance (ADR sp-013).
 *
 * <p>Joins the caller's own {@code @Transactional} method rather than starting its own: the claim
 * insert and the domain write it protects commit or roll back together (service-persistence: "State
 * and outcome commit atomically"). A caller that refuses a new request later in the same
 * transaction rolls its claim back with everything else, so a corrected retry under the same key
 * runs as a new request rather than replaying the refusal.
 *
 * <p>This method deliberately does NOT throw on a content mismatch itself — {@link
 * Claim#contentMismatch()} only flags it. Content is domain-blind here: this class does not know
 * whether the existing claim's resolved entity belongs to the caller's own tenant/owner. A caller
 * MUST resolve and scope-check the entity first (its existing ref-free-404 filter) and only consult
 * {@code contentMismatch()} — throwing {@link
 * com.specmorrow.common.exception.IdempotencyKeyReusedException} — once that scope check has
 * passed. Throwing here, before scope is known, would turn "a key reused for different content"
 * into an oracle: a caller who reuses (or guesses) someone else's key would get a distinguishable
 * `409` instead of the same ref-free `404` an unused key produces, disclosing that the key exists
 * at all.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class IdempotencyClaimService {
    private final IdempotencyKeyRepository repository;

    /**
     * @param existing the previously claimed row, when this key already resolved to one; {@code
     *     null} for a fresh claim or when no key was supplied
     * @param claimedId the id the caller's own entity should stamp onto its {@code
     *     idempotency_claim_id} column; {@code null} when no key was supplied
     * @param contentMismatch whether the retried request's content fingerprint differs from what
     *     the key was first claimed under; always {@code false} when not a replay. The caller MUST
     *     only act on this after confirming the replay target is its own (see class javadoc) —
     *     never before.
     */
    public record Claim(IdempotencyKey existing, Long claimedId, boolean contentMismatch) {
        public boolean isReplay() {
            return existing != null;
        }
    }

    /**
     * @param idempotencyKey the caller's key, or null — a request without one is executed normally
     *     and claims nothing (at-most-once is not guaranteed)
     * @param operation scopes the key to this operation, so the same key value used against two
     *     different operations cannot resolve each other's claim
     * @param contentFingerprint of the request being submitted, compared against what the key was
     *     first claimed under; {@code null} opts this call out of content verification entirely
     *     (every existing-key match then reports no mismatch, whatever the stored fingerprint) —
     *     for an operation whose replay contract is not "same content back"
     */
    public Claim claim(
            final String idempotencyKey, final String operation, final String contentFingerprint) {
        if (idempotencyKey == null) {
            return new Claim(null, null, false);
        }

        final Optional<IdempotencyKey> found =
                repository.findByIdempotencyKeyAndOperation(idempotencyKey, operation);
        if (found.isPresent()) {
            final IdempotencyKey existing = found.get();
            final boolean mismatch =
                    contentFingerprint != null
                            && existing.getContentFingerprint() != null
                            && !existing.getContentFingerprint().equals(contentFingerprint);
            return new Claim(existing, existing.getId(), mismatch);
        }

        try {
            final IdempotencyKey claimed =
                    repository.saveAndFlush(
                            IdempotencyKey.builder()
                                    .idempotencyKey(idempotencyKey)
                                    .operation(operation)
                                    .contentFingerprint(contentFingerprint)
                                    .createdAt(Instant.now())
                                    .build());
            return new Claim(null, claimed.getId(), false);
        } catch (final DataIntegrityViolationException e) {
            // A concurrent request with the same key won the claim; its outcome is authoritative.
            // Not a scope question — this conflict is real regardless of who's asking.
            throw new ConcurrentIdempotentRequestException();
        }
    }
}
