package com.specmorrow.openspec.repository;

import java.util.List;
import java.util.Optional;

import com.specmorrow.openspec.entity.OpenSpecSnapshot;
import com.specmorrow.project.entity.Project;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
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
}
