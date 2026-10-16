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
@AuditTable("pr_revision_audit")
@Table(name = "pr_revision")
@Getter
@NoArgsConstructor(access = PROTECTED)
public class PullRequestRevision extends AbstractModifyEntity {
    @Column(name = "binding_id", updatable = false, columnDefinition = "BIGINT")
    private Long bindingId;

    @Column(name = "number", updatable = false, columnDefinition = "BIGINT")
    private Long number;

    @Column(name = "head_sha", updatable = false, columnDefinition = "VARCHAR(64)")
    private String headSha;

    @Column(name = "payload", updatable = false, columnDefinition = "TEXT")
    private String payload;

    public PullRequestRevision(final Long bindingId, final Long number, final String headSha, final String payload) {
        setCreatedAt(Instant.now());
        this.bindingId = bindingId;
        this.number = number;
        this.headSha = headSha;
        this.payload = payload;
    }
}
