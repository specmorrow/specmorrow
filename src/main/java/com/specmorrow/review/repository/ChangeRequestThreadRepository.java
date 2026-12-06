package com.specmorrow.review.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.specmorrow.project.entity.Project;
import com.specmorrow.review.entity.ChangeRequestThread;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ChangeRequestThreadRepository extends JpaRepository<ChangeRequestThread, Long> {
    List<ChangeRequestThread> findAllByProjectAndRepositoryIdAndDeletedAtAfter(Project project, long repositoryId, Instant now);

    List<ChangeRequestThread> findAllByProjectAndDeletedAtAfter(Project project, Instant now);

    Optional<ChangeRequestThread> findByInternalRefAndDeletedAtAfter(String internalRef, Instant now);

    Optional<ChangeRequestThread> findByProjectAndNumberAndDeletedAtAfter(Project project, Integer number, Instant now);
}
