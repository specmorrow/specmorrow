package com.specmorrow.openspec.repository;

import java.util.Collection;
import java.util.List;

import com.specmorrow.openspec.entity.SpecRequirement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface SpecRequirementRepository extends JpaRepository<SpecRequirement, Long> {
    List<SpecRequirement> findAllBySnapshotIdOrderByCapabilityPathAscOrdinalAsc(long snapshotId);

    List<SpecRequirement> findAllBySnapshotIdAndCapabilityPathOrderByOrdinalAsc(long snapshotId, String capabilityPath);

    List<SpecRequirement> findAllBySnapshotIdAndRequirementIdIn(long snapshotId, Collection<String> ids);

    List<SpecRequirement> findAllBySnapshotIdAndCapabilityPathAndRequirementKey(
            long snapshotId, String capabilityPath, String requirementKey);

    List<SpecRequirement> findAllBySnapshotIdAndRequirementKeyIn(long snapshotId, Collection<String> keys);

    /** Identity of each requirement without its text, for conflict checks. */
    interface KeyRow {
        String getCapabilityPath();

        String getRequirementKey();

        String getRequirementId();
    }

    @Query("select r.capabilityPath as capabilityPath, r.requirementKey as requirementKey,"
            + " r.requirementId as requirementId from SpecRequirement r where r.snapshotId = :snapshotId")
    List<KeyRow> findKeysBySnapshotId(@Param("snapshotId") long snapshotId);
}
