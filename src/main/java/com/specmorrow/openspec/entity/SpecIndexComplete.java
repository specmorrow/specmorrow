package com.specmorrow.openspec.entity;

import java.time.Instant;

import com.specmorrow.common.entity.AbstractCreateEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import static lombok.AccessLevel.PROTECTED;

/** Marks a snapshot whose index is complete; only such snapshots are queryable (SP-K-0001). */
@Entity
@Table(name = "spec_index_complete")
@Getter
@NoArgsConstructor(access = PROTECTED)
public class SpecIndexComplete extends AbstractCreateEntity {
    @Column(name = "snapshot_id", nullable = false, updatable = false)
    private long snapshotId;

    @Column(name = "requirement_count", nullable = false, updatable = false)
    private int requirementCount;

    public SpecIndexComplete(final long snapshotId, final int requirementCount) {
        setCreatedAt(Instant.now());
        this.snapshotId = snapshotId;
        this.requirementCount = requirementCount;
    }
}
