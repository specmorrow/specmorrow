package com.specmorrow.openspec.repository;

import java.util.List;

import com.specmorrow.openspec.entity.OpenSpecSnapshot;
import com.specmorrow.openspec.entity.OpenSpecSnapshotPriorSpec;
import com.specmorrow.project.entity.Project;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface OpenSpecSnapshotPriorSpecRepository extends JpaRepository<OpenSpecSnapshotPriorSpec, Long> {
    List<OpenSpecSnapshotPriorSpec> findAllBySnapshotAndArchiveOrderByPathAsc(OpenSpecSnapshot snapshot, String archive);

    List<OpenSpecSnapshotPriorSpec> findAllBySnapshot(OpenSpecSnapshot snapshot);

    /** Everything any snapshot of this repository already learned; archived folders never change. */
    @Query(
            "select p from OpenSpecSnapshotPriorSpec p where p.snapshot.project = :project"
                    + " and p.snapshot.repositoryId = :repositoryId order by p.id desc")
    List<OpenSpecSnapshotPriorSpec> findAllKnown(
            @Param("project") Project project, @Param("repositoryId") long repositoryId);
}
