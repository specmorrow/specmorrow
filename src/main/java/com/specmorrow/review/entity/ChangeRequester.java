package com.specmorrow.review.entity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.specmorrow.common.entity.AbstractModifyEntity;
import com.specmorrow.project.entity.Project;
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

/**
 * Who a project's change was requested by; one live row per change name, replaced rather than edited so the
 * history stays. A null requester records that it was cleared; see openspec/specs/review/spec.md.
 */
@Entity
@Audited
@AuditTable("change_requester_audit")
@Table(name = "change_requester")
@Getter
@NoArgsConstructor(access = PROTECTED)
public class ChangeRequester extends AbstractModifyEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false, updatable = false)
    private Project project;

    @Column(name = "change_name", nullable = false, updatable = false)
    private String changeName;

    @Column(updatable = false)
    private String requester;

    @Column(name = "set_by", nullable = false, updatable = false)
    private String setBy;

    // The idempotency claim that created this row, so a retry under the same key finds it (ADR sp-013).
    @Column(name = "claim_id", updatable = false)
    private Long claimId;

    public ChangeRequester(final Project project, final String changeName, final String requester, final String setBy, final Long claimId) {
        setCreatedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        this.project = project;
        this.changeName = changeName;
        this.requester = requester;
        this.setBy = setBy;
        this.claimId = claimId;
    }
}
