package com.specmorrow.openspec.repository;

import com.specmorrow.openspec.entity.PullRequestSweepCursor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PullRequestSweepCursorRepository extends JpaRepository<PullRequestSweepCursor, Long> {
    java.util.Optional<PullRequestSweepCursor> findFirstByDeletedAtAfterOrderByIdAsc(java.time.Instant now);

}
