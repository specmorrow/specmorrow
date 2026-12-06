package com.specmorrow.openspec.repository;

import com.specmorrow.openspec.entity.SpecIndexComplete;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SpecIndexCompleteRepository extends JpaRepository<SpecIndexComplete, Long> {
    boolean existsBySnapshotId(long snapshotId);
}
