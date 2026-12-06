package com.specmorrow.openspec.entity;

import java.time.Instant;

import com.specmorrow.common.entity.AbstractCreateEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import static lombok.AccessLevel.PROTECTED;

/** A capability of a snapshot's baseline, as read by the spec index (SP-K-0001). Insert-only, so not audited. */
@Entity
@Table(name = "spec_capability")
@Getter
@NoArgsConstructor(access = PROTECTED)
public class SpecCapability extends AbstractCreateEntity {
    @Column(name = "snapshot_id", nullable = false, updatable = false)
    private long snapshotId;

    @Column(nullable = false, length = 500, updatable = false)
    private String path;

    @Column(name = "sidebar_label", length = 255, updatable = false)
    private String sidebarLabel;

    @Column(columnDefinition = "TEXT", updatable = false)
    private String purpose;

    @Column(name = "requirement_count", nullable = false, updatable = false)
    private int requirementCount;

    public SpecCapability(final long snapshotId, final String path, final String sidebarLabel, final String purpose,
            final int requirementCount) {
        setCreatedAt(Instant.now());
        this.snapshotId = snapshotId;
        this.path = path;
        this.sidebarLabel = sidebarLabel;
        this.purpose = purpose;
        this.requirementCount = requirementCount;
    }
}
