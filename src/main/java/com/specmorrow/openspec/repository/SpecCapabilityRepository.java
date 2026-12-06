package com.specmorrow.openspec.repository;

import java.util.List;

import com.specmorrow.openspec.entity.SpecCapability;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SpecCapabilityRepository extends JpaRepository<SpecCapability, Long> {
    List<SpecCapability> findAllBySnapshotIdOrderByPathAsc(long snapshotId);
}
