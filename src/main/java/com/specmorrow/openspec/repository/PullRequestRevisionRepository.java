package com.specmorrow.openspec.repository;

import com.specmorrow.openspec.entity.PullRequestRevision;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PullRequestRevisionRepository extends JpaRepository<PullRequestRevision, Long> {
    java.util.Optional<PullRequestRevision> findByBindingIdAndNumberAndHeadShaAndDeletedAtAfter(Long bindingId, Long number, String headSha, java.time.Instant now);
}
