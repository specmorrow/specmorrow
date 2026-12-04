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
@AuditTable("pr_sweep_cursor_audit")
@Table(name = "pr_sweep_cursor")
@Getter
@Setter
@NoArgsConstructor(access = PROTECTED)
public class PullRequestSweepCursor extends AbstractModifyEntity {
    @Column(name = "last_binding_id", columnDefinition = "BIGINT")
    private Long lastBindingId;

    public PullRequestSweepCursor(final Long lastBindingId) {
        setCreatedAt(Instant.now());
        this.lastBindingId = lastBindingId;
    }
}
