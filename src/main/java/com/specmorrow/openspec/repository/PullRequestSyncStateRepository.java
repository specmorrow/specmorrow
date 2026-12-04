package com.specmorrow.openspec.repository;

import com.specmorrow.openspec.entity.PullRequestSyncState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PullRequestSyncStateRepository extends JpaRepository<PullRequestSyncState, Long> {
    java.util.Optional<PullRequestSyncState> findByBindingIdAndDeletedAtAfter(Long bindingId, java.time.Instant now);
}
