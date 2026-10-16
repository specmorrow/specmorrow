package com.specmorrow.openspec.entity;

import java.time.Instant;

import com.specmorrow.common.entity.AbstractModifyEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.envers.AuditTable;
import org.hibernate.envers.Audited;

import static lombok.AccessLevel.PROTECTED;

@Entity
@Audited
@AuditTable("pr_sync_outcome_audit")
@Table(name = "pr_sync_outcome")
@Getter
@NoArgsConstructor(access = PROTECTED)
public class PullRequestSyncOutcome extends AbstractModifyEntity {
    @Column(name = "claim_id", updatable = false, columnDefinition = "BIGINT")
    private Long claimId;

    @Column(name = "project_id", updatable = false, columnDefinition = "BIGINT")
    private Long projectId;

    @Column(name = "subject", updatable = false, columnDefinition = "VARCHAR(255)")
    private String subject;

    @Column(name = "payload", updatable = false, columnDefinition = "TEXT")
    private String payload;

    public PullRequestSyncOutcome(final Long claimId, final Long projectId, final String subject, final String payload) {
        setCreatedAt(Instant.now());
        this.claimId = claimId;
        this.projectId = projectId;
        this.subject = subject;
        this.payload = payload;
    }
}
