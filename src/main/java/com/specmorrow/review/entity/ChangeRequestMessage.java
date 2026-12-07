package com.specmorrow.review.entity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.specmorrow.common.entity.AbstractModifyEntity;
import com.specmorrow.common.reference.HasInternalRef;
import com.specmorrow.common.reference.ReferenceType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.envers.AuditTable;
import org.hibernate.envers.Audited;

import static lombok.AccessLevel.PROTECTED;

@Entity
@Audited
@AuditTable("change_request_message_audit")
@Table(name = "change_request_message")
@Getter
@NoArgsConstructor(access = PROTECTED)
public class ChangeRequestMessage extends AbstractModifyEntity implements HasInternalRef {
    // Null on messages saved before message references existed.
    @Column(name = "internal_ref", length = 64, updatable = false)
    private String internalRef;

    @Override
    public ReferenceType referenceType() {
        return ReferenceType.COMMENT;
    }

    @Override
    public void internalRef(final String internalRef) {
        this.internalRef = internalRef;
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "thread_id", nullable = false, updatable = false)
    private ChangeRequestThread thread;

    @Column(nullable = false, length = 16, updatable = false)
    private String kind;

    @Column(columnDefinition = "TEXT", updatable = false)
    private String body;

    @Column(length = 32, updatable = false)
    private String status;

    @Column(nullable = false, updatable = false)
    private String author;

    // The idempotency claim that created this message, so a retry under the same key finds it (ADR sp-013).
    @Column(name = "claim_id", updatable = false)
    private Long claimId;

    public ChangeRequestMessage(final ChangeRequestThread thread, final String kind, final String body, final String status,
            final String author, final Long claimId) {
        setCreatedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        this.thread = thread;
        this.kind = kind;
        this.body = body;
        this.status = status;
        this.author = author;
        this.claimId = claimId;
    }
}
