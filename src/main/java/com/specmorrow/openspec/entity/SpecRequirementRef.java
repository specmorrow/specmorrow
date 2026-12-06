package com.specmorrow.openspec.entity;

import java.time.Instant;

import com.specmorrow.common.entity.AbstractCreateEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import static lombok.AccessLevel.PROTECTED;

/** A reference from one baseline requirement to the ID of another (SP-K-0002). Insert-only, so not audited. */
@Entity
@Table(name = "spec_requirement_ref")
@Getter
@NoArgsConstructor(access = PROTECTED)
public class SpecRequirementRef extends AbstractCreateEntity {
    @Column(name = "snapshot_id", nullable = false, updatable = false)
    private long snapshotId;

    @Column(name = "capability_path", nullable = false, length = 500, updatable = false)
    private String capabilityPath;

    @Column(name = "from_requirement", nullable = false, length = 1000, updatable = false)
    private String fromRequirement;

    @Column(name = "to_requirement", nullable = false, length = 100, updatable = false)
    private String toRequirement;

    public SpecRequirementRef(final long snapshotId, final String capabilityPath, final String fromRequirement,
            final String toRequirement) {
        setCreatedAt(Instant.now());
        this.snapshotId = snapshotId;
        this.capabilityPath = capabilityPath;
        this.fromRequirement = fromRequirement;
        this.toRequirement = toRequirement;
    }
}
