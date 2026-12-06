package com.specmorrow.openspec.repository;

import java.util.List;

import com.specmorrow.openspec.entity.SpecRequirementRef;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SpecRequirementRefRepository extends JpaRepository<SpecRequirementRef, Long> {
    List<SpecRequirementRef> findAllBySnapshotId(long snapshotId);
}
