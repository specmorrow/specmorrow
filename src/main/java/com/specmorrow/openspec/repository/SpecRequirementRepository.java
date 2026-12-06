package com.specmorrow.openspec.repository;

import java.util.List;

import com.specmorrow.openspec.entity.SpecRequirement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SpecRequirementRepository extends JpaRepository<SpecRequirement, Long> {
    List<SpecRequirement> findAllBySnapshotIdOrderByCapabilityPathAscOrdinalAsc(long snapshotId);
}
