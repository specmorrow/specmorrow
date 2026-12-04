package com.specmorrow.common.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Shared durable keys and request fingerprints for operations using {@link
 * com.specmorrow.common.service.IdempotencyClaimService}.
 */
@Getter
@Entity
@Table(
        name = "idempotency_key",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "UQ_IDEMPOTENCY_KEY",
                        columnNames = {"idempotency_key", "operation"}))
@SuperBuilder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@EntityListeners(AuditingEntityListener.class)
public class IdempotencyKey {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "idempotency_key", nullable = false)
    private String idempotencyKey;

    @Column(name = "operation", nullable = false)
    private String operation;

    /**
     * Whole-request fingerprint; null is reserved for legacy rows or explicitly opted-out
     * operations.
     */
    @Column(name = "content_fingerprint", length = 64)
    private String contentFingerprint;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
