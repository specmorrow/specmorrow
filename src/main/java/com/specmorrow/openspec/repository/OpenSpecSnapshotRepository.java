package com.specmorrow.openspec.repository;

import java.util.List;
import java.util.Optional;

import com.specmorrow.openspec.entity.OpenSpecSnapshot;
import com.specmorrow.project.entity.Project;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface OpenSpecSnapshotRepository extends JpaRepository<OpenSpecSnapshot, Long> {
    Optional<OpenSpecSnapshot> findByProjectAndSourceCommitSha(Project project, String sha);

    Optional<OpenSpecSnapshot> findByProjectAndSourceCommitShaAndRepositoryId(
            Project project, String sha, long repositoryId);

    List<OpenSpecSnapshot> findAllByProjectOrderBySyncedAtDesc(Project project);

    Optional<OpenSpecSnapshot> findByProjectAndSourceCommitShaAndRepositoryIdAndId(
            Project project, String sha, long rid, long id);

    /** The newest snapshot of every project, for the spec index backfill. */
    @Query("select s from OpenSpecSnapshot s where s.syncedAt = (select max(x.syncedAt) from OpenSpecSnapshot x"
            + " where x.project = s.project)")
    List<OpenSpecSnapshot> findLatestPerProject();

    /** Newest first; only snapshots whose index is complete (SP-K-0001). Pass a page of size 1 for the latest. */
    @Query("select s from OpenSpecSnapshot s where s.project = :project and exists (select c.id from SpecIndexComplete c"
            + " where c.snapshotId = s.id) order by s.syncedAt desc, s.id desc")
    List<OpenSpecSnapshot> findIndexed(@Param("project") Project project, Pageable pageable);
}
