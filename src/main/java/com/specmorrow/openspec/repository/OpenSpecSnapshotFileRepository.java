package com.specmorrow.openspec.repository;

import java.util.List;

import com.specmorrow.openspec.entity.OpenSpecSnapshot;
import com.specmorrow.openspec.entity.OpenSpecSnapshotFile;
import com.specmorrow.project.entity.Project;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface OpenSpecSnapshotFileRepository extends JpaRepository<OpenSpecSnapshotFile, Long> {
    List<OpenSpecSnapshotFile> findAllBySnapshotOrderByPathAsc(OpenSpecSnapshot snapshot);

    List<OpenSpecSnapshotFile> findAllBySnapshotProjectAndSnapshotRepositoryIdAndPathOrderBySnapshotSyncedAtDesc(Project project, long repositoryId, String path);
}
