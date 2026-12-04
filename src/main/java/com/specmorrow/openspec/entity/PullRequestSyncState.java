package com.specmorrow.openspec.entity;

import java.time.Instant;

import com.specmorrow.common.entity.AbstractModifyEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.envers.AuditTable;
import org.hibernate.envers.Audited;

import static lombok.AccessLevel.PROTECTED;

@Entity
@Audited
@AuditTable("pr_sync_state_audit")
@Table(name = "pr_sync_state")
@Getter
@Setter
@NoArgsConstructor(access = PROTECTED)
public class PullRequestSyncState extends AbstractModifyEntity {
    @Column(name = "binding_id", columnDefinition = "BIGINT")
    private Long bindingId;

    @Column(name = "last_attempt_at", columnDefinition = "TIMESTAMP(6) WITH TIME ZONE")
    private Instant lastAttemptAt;

    @Column(name = "last_successful_at", columnDefinition = "TIMESTAMP(6) WITH TIME ZONE")
    private Instant lastSuccessfulAt;

    @Column(name = "payload", columnDefinition = "TEXT")
    private String payload;

    @Column(name = "error", columnDefinition = "VARCHAR(500)")
    private String error;

    @Column(name = "retry_after")
    private Instant retryAfter;

    public PullRequestSyncState(final Long bindingId, final Instant lastAttemptAt, final Instant lastSuccessfulAt, final String payload, final String error) {
        setCreatedAt(Instant.now());
        this.bindingId = bindingId;
        this.lastAttemptAt = lastAttemptAt;
        this.lastSuccessfulAt = lastSuccessfulAt;
        this.payload = payload;
        this.error = error;
    }
}
