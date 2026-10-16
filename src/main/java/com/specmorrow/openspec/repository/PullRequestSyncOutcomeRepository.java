package com.specmorrow.openspec.repository;

import com.specmorrow.openspec.entity.PullRequestSyncOutcome;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PullRequestSyncOutcomeRepository extends JpaRepository<PullRequestSyncOutcome, Long> {
    java.util.Optional<PullRequestSyncOutcome> findByClaimIdAndDeletedAtAfter(Long claimId, java.time.Instant now);
}
